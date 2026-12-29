package dev.arroziqi.lab.checkout;

public record StockReport(long productId, int stock, long confirmed, long rejected) {
}
