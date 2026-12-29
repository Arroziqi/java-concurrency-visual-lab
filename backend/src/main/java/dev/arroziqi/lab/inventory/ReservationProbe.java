package dev.arroziqi.lab.inventory;

/**
 * Observes the steps of one reservation. The visual simulation turns the callbacks into events;
 * the benchmark uses {@link #NONE} so that observation does not distort the measurement.
 */
public interface ReservationProbe {

    ReservationProbe NONE = new ReservationProbe() {};

    default void lockWaiting() {}

    default void lockAcquired() {}

    /** Called while the lock is still held, so observers never see two owners at once. */
    default void lockReleasing() {}

    default void stockRead(int available) {}

    default void stockUpdated(int remaining) {}

    default void updateConflicted(int expected) {}

    /** Simulated business work between reading the stock and writing it back. */
    default void work() throws InterruptedException {}
}
