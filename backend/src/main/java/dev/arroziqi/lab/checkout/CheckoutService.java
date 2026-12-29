package dev.arroziqi.lab.checkout;

import dev.arroziqi.lab.checkout.CheckoutException.Reason;
import dev.arroziqi.lab.checkout.CheckoutRepository.StockRow;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/** Reserves one unit per idempotency key. The key, the stock and the outcome commit together. */
@Service
@Profile("postgres")
public class CheckoutService {
    static final int MAX_OPTIMISTIC_ATTEMPTS = 20;

    private final CheckoutRepository repository;
    private final TransactionTemplate transaction;
    private final ReentrantLock jvmLock = new ReentrantLock();

    CheckoutService(CheckoutRepository repository, TransactionTemplate transaction) {
        this.repository = repository;
        this.transaction = transaction;
    }

    public Reservation reserve(long productId, String idempotencyKey, CheckoutStrategy strategy) {
        if (strategy != CheckoutStrategy.JVM_LOCK) {
            return transaction.execute(status -> reserveOnce(productId, idempotencyKey, strategy));
        }
        // The lock wraps the transaction. Released before the commit, it would let the next thread
        // read the old stock: the classic "synchronized inside @Transactional" bug.
        jvmLock.lock();
        try {
            return transaction.execute(status -> reserveOnce(productId, idempotencyKey, strategy));
        } finally {
            jvmLock.unlock();
        }
    }

    public StockReport report(long productId) {
        return repository.report(productId).orElseThrow(() -> notFound(productId));
    }

    public StockReport reset(long productId, int stock) {
        transaction.executeWithoutResult(status -> repository.reset(productId, stock));
        return report(productId);
    }

    private Reservation reserveOnce(long productId, String idempotencyKey, CheckoutStrategy strategy) {
        if (repository.readStock(productId).isEmpty()) {
            throw notFound(productId);
        }
        UUID id = UUID.randomUUID();
        if (!repository.claimKey(id, productId, idempotencyKey)) {
            Reservation earlier = repository.findByKey(idempotencyKey);
            if (earlier.productId() != productId) {
                throw new CheckoutException(Reason.KEY_REUSED_FOR_ANOTHER_PRODUCT,
                        "This Idempotency-Key was already used for another product");
            }
            return earlier;
        }
        ReservationStatus outcome = takeOne(productId, strategy)
                ? ReservationStatus.CONFIRMED : ReservationStatus.REJECTED;
        repository.finish(id, outcome);
        return new Reservation(id, productId, outcome, false);
    }

    private boolean takeOne(long productId, CheckoutStrategy strategy) {
        return switch (strategy) {
            case NAIVE, JVM_LOCK -> writeBack(productId, repository.readStock(productId).orElseThrow());
            case PESSIMISTIC -> writeBack(productId, repository.lockStock(productId));
            case OPTIMISTIC -> takeOneOptimistically(productId);
            case ATOMIC_UPDATE -> repository.decrementIfAvailable(productId);
        };
    }

    private boolean writeBack(long productId, StockRow row) {
        if (row.stock() <= 0) {
            return false;
        }
        repository.writeStock(productId, row.stock() - 1);
        return true;
    }

    /** Works inside one transaction because READ COMMITTED gives every statement a fresh snapshot. */
    private boolean takeOneOptimistically(long productId) {
        for (int attempt = 0; attempt < MAX_OPTIMISTIC_ATTEMPTS; attempt++) {
            StockRow row = repository.readStock(productId).orElseThrow();
            if (row.stock() <= 0) {
                return false;
            }
            if (repository.writeStockIfUnchanged(productId, row.stock() - 1, row.version())) {
                return true;
            }
        }
        // Rolls the whole transaction back, so the client can safely retry with the same key.
        throw new CheckoutException(Reason.TOO_MUCH_CONTENTION,
                "Gave up after " + MAX_OPTIMISTIC_ATTEMPTS + " conflicting updates; retry with the same key");
    }

    private static CheckoutException notFound(long productId) {
        return new CheckoutException(Reason.PRODUCT_NOT_FOUND, "Product " + productId + " does not exist");
    }
}
