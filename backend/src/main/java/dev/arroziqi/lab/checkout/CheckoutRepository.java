package dev.arroziqi.lab.checkout;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/** Plain SQL on purpose: the locking behaviour under study should be visible, not generated. */
@Repository
@Profile("postgres")
class CheckoutRepository {
    record StockRow(int stock, long version) {
    }

    private final JdbcClient jdbc;

    CheckoutRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<StockRow> readStock(long productId) {
        return jdbc.sql("SELECT stock, version FROM product WHERE id = ?")
                .param(productId).query(StockRow.class).optional();
    }

    /**
     * NO KEY UPDATE, not plain UPDATE: inserting the reservation already took a KEY SHARE lock on
     * this row through the foreign key. Two transactions holding KEY SHARE and both asking for
     * FOR UPDATE would deadlock.
     */
    StockRow lockStock(long productId) {
        return jdbc.sql("SELECT stock, version FROM product WHERE id = ? FOR NO KEY UPDATE")
                .param(productId).query(StockRow.class).single();
    }

    void writeStock(long productId, int stock) {
        jdbc.sql("UPDATE product SET stock = ?, version = version + 1 WHERE id = ?")
                .params(stock, productId).update();
    }

    boolean writeStockIfUnchanged(long productId, int stock, long expectedVersion) {
        return jdbc.sql("UPDATE product SET stock = ?, version = version + 1 WHERE id = ? AND version = ?")
                .params(stock, productId, expectedVersion).update() == 1;
    }

    boolean decrementIfAvailable(long productId) {
        return jdbc.sql("UPDATE product SET stock = stock - 1, version = version + 1 WHERE id = ? AND stock > 0")
                .param(productId).update() == 1;
    }

    /**
     * Claims the idempotency key. When another transaction is inserting the same key, PostgreSQL
     * waits for it to finish, so exactly one request ever does the work.
     */
    boolean claimKey(UUID reservationId, long productId, String idempotencyKey) {
        return jdbc.sql("""
                INSERT INTO reservation (id, product_id, idempotency_key, status)
                VALUES (?, ?, ?, 'PENDING')
                ON CONFLICT (idempotency_key) DO NOTHING
                """).params(reservationId, productId, idempotencyKey).update() == 1;
    }

    void finish(UUID reservationId, ReservationStatus status) {
        jdbc.sql("UPDATE reservation SET status = ? WHERE id = ?").params(status.name(), reservationId).update();
    }

    Reservation findByKey(String idempotencyKey) {
        return jdbc.sql("SELECT id, product_id, status FROM reservation WHERE idempotency_key = ?")
                .param(idempotencyKey)
                .query((row, index) -> new Reservation(row.getObject("id", UUID.class), row.getLong("product_id"),
                        ReservationStatus.valueOf(row.getString("status")), true))
                .single();
    }

    Optional<StockReport> report(long productId) {
        return jdbc.sql("""
                SELECT p.id AS product_id, p.stock,
                       count(*) FILTER (WHERE r.status = 'CONFIRMED') AS confirmed,
                       count(*) FILTER (WHERE r.status = 'REJECTED')  AS rejected
                FROM product p LEFT JOIN reservation r ON r.product_id = p.id
                WHERE p.id = ? GROUP BY p.id
                """).param(productId).query(StockReport.class).optional();
    }

    void reset(long productId, int stock) {
        jdbc.sql("DELETE FROM reservation WHERE product_id = ?").param(productId).update();
        jdbc.sql("UPDATE product SET stock = ?, version = 0 WHERE id = ?").params(stock, productId).update();
    }
}
