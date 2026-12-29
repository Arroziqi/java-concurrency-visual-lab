package dev.arroziqi.lab.checkout;

import dev.arroziqi.lab.ConcurrencyVisualLabApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Two application contexts share one PostgreSQL, like two instances behind a load balancer: each
 * has its own JVM lock and its own connection pool. Uses LAB_DB_URL when set, else Testcontainers.
 */
@Timeout(60)
class CheckoutIT {
    private static final long PRODUCT = 1;
    private static final int STOCK = 50;

    private static PostgreSQLContainer<?> container;
    private static ConfigurableApplicationContext firstInstance;
    private static ConfigurableApplicationContext secondInstance;
    private static CheckoutService first;
    private static CheckoutService second;

    @BeforeAll
    static void startTwoInstances() {
        String url = System.getenv("LAB_DB_URL");
        String user = System.getenv().getOrDefault("LAB_DB_USER", "lab");
        String password = System.getenv().getOrDefault("LAB_DB_PASSWORD", "lab");
        if (url == null) {
            container = new PostgreSQLContainer<>("postgres:17-alpine");
            container.start();
            url = container.getJdbcUrl();
            user = container.getUsername();
            password = container.getPassword();
        }
        firstInstance = startInstance(url, user, password);
        secondInstance = startInstance(url, user, password);
        first = firstInstance.getBean(CheckoutService.class);
        second = secondInstance.getBean(CheckoutService.class);
    }

    @AfterAll
    static void stop() {
        if (secondInstance != null) secondInstance.close();
        if (firstInstance != null) firstInstance.close();
        if (container != null) container.stop();
    }

    @BeforeEach
    void reset() {
        first.reset(PRODUCT, STOCK);
    }

    @ParameterizedTest
    @EnumSource(value = CheckoutStrategy.class, names = {"PESSIMISTIC", "ATOMIC_UPDATE"})
    void databaseGuardsSellExactlyTheStockAcrossTwoInstances(CheckoutStrategy strategy) throws Exception {
        Outcome outcome = race(strategy, first, second);

        assertThat(outcome).isEqualTo(new Outcome(STOCK, 150, 0));
        assertThat(first.report(PRODUCT)).isEqualTo(new StockReport(PRODUCT, 0, STOCK, 150));
    }

    /** Optimistic locking may give up under heavy contention, but whatever it confirms is correct. */
    @Test
    void optimisticLockNeverOversellsAcrossTwoInstances() throws Exception {
        Outcome outcome = race(CheckoutStrategy.OPTIMISTIC, first, second);

        StockReport report = first.report(PRODUCT);
        assertThat(report.confirmed()).isEqualTo(outcome.confirmed()).isEqualTo(STOCK - report.stock());
    }

    @Test
    void jvmLockIsCorrectOnOneInstance() throws Exception {
        race(CheckoutStrategy.JVM_LOCK, first, first);

        assertThat(first.report(PRODUCT)).isEqualTo(new StockReport(PRODUCT, 0, STOCK, 150));
    }

    @Test
    void jvmLockOversellsOnTwoInstances() throws Exception {
        race(CheckoutStrategy.JVM_LOCK, first, second);

        assertThat(first.report(PRODUCT).confirmed()).isGreaterThan(STOCK);
    }

    @Test
    void theCheckConstraintDoesNotStopLostUpdates() throws Exception {
        race(CheckoutStrategy.NAIVE, first, second);

        StockReport report = first.report(PRODUCT);
        assertThat(report.stock()).isNotNegative();
        assertThat(report.confirmed()).isGreaterThan(STOCK);
    }

    @Test
    void concurrentRetriesWithOneKeyReserveOneUnit() throws Exception {
        String key = UUID.randomUUID().toString();
        List<Future<Reservation>> replies = new ArrayList<>();
        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 20; i++) {
                CheckoutService instance = i % 2 == 0 ? first : second;
                replies.add(clients.submit(() -> instance.reserve(PRODUCT, key, CheckoutStrategy.ATOMIC_UPDATE)));
            }
        }
        List<Reservation> reservations = new ArrayList<>();
        for (Future<Reservation> reply : replies) {
            reservations.add(reply.get());
        }
        assertThat(reservations).extracting(Reservation::id).containsOnly(reservations.getFirst().id());
        assertThat(reservations).extracting(Reservation::status).containsOnly(ReservationStatus.CONFIRMED);
        assertThat(reservations).filteredOn(reservation -> !reservation.replayed()).hasSize(1);
        assertThat(first.report(PRODUCT).stock()).isEqualTo(STOCK - 1);
    }

    @Test
    void aKeyCannotBeReusedForAnotherProduct() {
        firstInstance.getBean(JdbcClient.class)
                .sql("INSERT INTO product (id, name, stock) VALUES (2, 'Other', 5) ON CONFLICT DO NOTHING").update();
        String key = UUID.randomUUID().toString();
        first.reserve(PRODUCT, key, CheckoutStrategy.ATOMIC_UPDATE);

        assertThatThrownBy(() -> first.reserve(2, key, CheckoutStrategy.ATOMIC_UPDATE))
                .isInstanceOf(CheckoutException.class).hasMessageContaining("another product");
    }

    @Test
    void anUnknownProductIsReported() {
        assertThatThrownBy(() -> first.reserve(999, "missing", CheckoutStrategy.ATOMIC_UPDATE))
                .isInstanceOf(CheckoutException.class).hasMessageContaining("does not exist");
    }

    private record Outcome(int confirmed, int rejected, int gaveUp) {
    }

    /** 200 clients, released together, alternating between the two services. */
    private static Outcome race(CheckoutStrategy strategy, CheckoutService a, CheckoutService b) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Reservation>> replies = new ArrayList<>();
        int confirmed = 0;
        int rejected = 0;
        int gaveUp = 0;
        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 200; i++) {
                CheckoutService instance = i % 2 == 0 ? a : b;
                replies.add(clients.submit(() -> {
                    start.await();
                    return instance.reserve(PRODUCT, UUID.randomUUID().toString(), strategy);
                }));
            }
            start.countDown();
            for (Future<Reservation> reply : replies) {
                try {
                    if (reply.get().status() == ReservationStatus.CONFIRMED) confirmed++;
                    else rejected++;
                } catch (ExecutionException exception) {
                    assertThat(exception.getCause()).isInstanceOf(CheckoutException.class);
                    gaveUp++;
                }
            }
        }
        return new Outcome(confirmed, rejected, gaveUp);
    }

    private static ConfigurableApplicationContext startInstance(String url, String user, String password) {
        return new SpringApplicationBuilder(ConcurrencyVisualLabApplication.class)
                .web(WebApplicationType.NONE)
                .profiles("postgres")
                .run("--spring.datasource.url=" + url, "--spring.datasource.username=" + user,
                        "--spring.datasource.password=" + password);
    }
}
