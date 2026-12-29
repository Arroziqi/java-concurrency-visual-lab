package dev.arroziqi.lab.inventory;

/**
 * Deliberately broken: check-then-act without mutual exclusion.
 *
 * <p>{@code volatile} makes every write visible but does not make read-check-write atomic, so two
 * threads can read the same value and both sell the same unit (a lost update).
 */
final class UnsafeInventory implements Inventory {
    private volatile int stock;

    UnsafeInventory(int initialStock) {
        this.stock = initialStock;
    }

    @Override
    public boolean tryReserve(ReservationProbe probe) throws InterruptedException {
        int available = stock;
        probe.stockRead(available);
        probe.work();
        if (available <= 0) {
            return false;
        }
        stock = available - 1;
        probe.stockUpdated(available - 1);
        return true;
    }

    @Override
    public int remaining() {
        return stock;
    }
}
