package dev.arroziqi.lab.inventory;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Optimistic and lock-free: write only if nobody changed the value since it was read, else retry.
 * ABA is not a concern because the stock only ever decreases.
 */
final class CompareAndSetInventory implements Inventory {
    private final AtomicInteger stock;

    CompareAndSetInventory(int initialStock) {
        this.stock = new AtomicInteger(initialStock);
    }

    @Override
    public boolean tryReserve(ReservationProbe probe) throws InterruptedException {
        while (true) {
            int available = stock.get();
            probe.stockRead(available);
            probe.work();
            if (available <= 0) {
                return false;
            }
            if (stock.compareAndSet(available, available - 1)) {
                probe.stockUpdated(available - 1);
                return true;
            }
            probe.updateConflicted(available);
        }
    }

    @Override
    public int remaining() {
        return stock.get();
    }
}
