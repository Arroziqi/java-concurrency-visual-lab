package dev.arroziqi.lab.checkout;

/** An expected failure of a checkout request; the API maps each reason to an HTTP status. */
public class CheckoutException extends RuntimeException {
    public enum Reason { PRODUCT_NOT_FOUND, KEY_REUSED_FOR_ANOTHER_PRODUCT, TOO_MUCH_CONTENTION }

    private final Reason reason;

    public CheckoutException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
