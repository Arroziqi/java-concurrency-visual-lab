package dev.arroziqi.lab.inventory;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@Timeout(30)
class InventoryStrategyTest {

    @ParameterizedTest
    @EnumSource(value = StrategyType.class, names = "UNSAFE", mode = EnumSource.Mode.EXCLUDE)
    void safeStrategiesSellExactlyTheStock(StrategyType type) throws Exception {
        for (int round = 0; round < 20; round++) {
            Inventory inventory = type.create(100);
            assertThat(reserveConcurrently(inventory, 16, 2_000)).isEqualTo(100);
            assertThat(inventory.remaining()).isZero();
        }
    }

    @ParameterizedTest
    @EnumSource(StrategyType.class)
    void everyStrategyIsCorrectOnASingleThread(StrategyType type) throws Exception {
        Inventory inventory = type.create(2);
        assertThat(inventory.tryReserve(ReservationProbe.NONE)).isTrue();
        assertThat(inventory.tryReserve(ReservationProbe.NONE)).isTrue();
        assertThat(inventory.tryReserve(ReservationProbe.NONE)).isFalse();
        assertThat(inventory.remaining()).isZero();
    }

    /** Forces the bad interleaving instead of hoping for it: both threads read before either writes. */
    @RepeatedTest(5)
    void unsafeStrategySellsTheLastUnitTwice() throws Exception {
        Inventory inventory = StrategyType.UNSAFE.create(1);
        CyclicBarrier bothHaveRead = new CyclicBarrier(2);
        ReservationProbe probe = new ReservationProbe() {
            @Override
            public void stockRead(int available) {
                try {
                    bothHaveRead.await();
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            }
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = pool.submit(() -> inventory.tryReserve(probe));
            Future<Boolean> second = pool.submit(() -> inventory.tryReserve(probe));
            assertThat(first.get()).isTrue();
            assertThat(second.get()).isTrue();
        }
        assertThat(inventory.remaining()).isZero();
    }

    @Test
    void waitingForTheReentrantLockCanBeInterrupted() throws Exception {
        Inventory inventory = StrategyType.REENTRANT_LOCK.create(2);
        Thread[] waiter = new Thread[1];
        boolean[] interrupted = new boolean[1];
        inventory.tryReserve(new ReservationProbe() {
            @Override
            public void work() throws InterruptedException {
                waiter[0] = Thread.ofPlatform().start(() -> {
                    try {
                        inventory.tryReserve(NONE);
                    } catch (InterruptedException exception) {
                        interrupted[0] = true;
                    }
                });
                waiter[0].interrupt();
                waiter[0].join();
            }
        });
        assertThat(interrupted[0]).isTrue();
        assertThat(inventory.remaining()).isEqualTo(1);
    }

    private static int reserveConcurrently(Inventory inventory, int threads, int requests) throws Exception {
        CyclicBarrier start = new CyclicBarrier(threads);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++) {
                results.add(pool.submit(() -> {
                    start.await();
                    int sold = 0;
                    for (int i = 0; i < requests / threads; i++) {
                        if (inventory.tryReserve(ReservationProbe.NONE)) {
                            sold++;
                        }
                    }
                    return sold;
                }));
            }
            int total = 0;
            for (Future<Integer> result : results) {
                total += result.get();
            }
            return total;
        }
    }
}
