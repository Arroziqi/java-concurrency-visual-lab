package dev.arroziqi.lab.checkout;

/** The ways the checkout can guard one product row that several application instances share. */
public enum CheckoutStrategy {
    /** Read, check, write back. Broken even on one instance. */
    NAIVE,
    /** NAIVE behind a JVM lock. Correct on one instance, broken on two. */
    JVM_LOCK,
    /** SELECT ... FOR NO KEY UPDATE, then write. */
    PESSIMISTIC,
    /** Compare a version column, retry on conflict. */
    OPTIMISTIC,
    /** One conditional UPDATE; the database does the check and the write together. */
    ATOMIC_UPDATE
}
