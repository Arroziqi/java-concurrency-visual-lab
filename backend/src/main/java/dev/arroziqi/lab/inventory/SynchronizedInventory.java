package dev.arroziqi.lab.inventory;

/** Intrinsic lock: the least code, but waiting cannot be interrupted, timed out or made fair. */
final class SynchronizedInventory implements Inventory {
    private final Object monitor = new Object();
    // Written only while holding the monitor; volatile lets observers read it without queueing.
    private volatile int stock;

    SynchronizedInventory(int initialStock) {
        this.stock = initialStock;
    }

    @Override
    public boolean tryReserve(ReservationProbe probe) throws InterruptedException {
        probe.lockWaiting();
        synchronized (monitor) {
            probe.lockAcquired();
            try {
                int available = stock;
                probe.stockRead(available);
                probe.work();
                if (available <= 0) {
                    return false;
                }
                stock = available - 1;
                probe.stockUpdated(available - 1);
                return true;
            } finally {
                probe.lockReleasing();
            }
        }
    }

    @Override
    public int remaining() {
        return stock;
    }
}
