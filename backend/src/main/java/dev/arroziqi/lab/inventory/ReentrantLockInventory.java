package dev.arroziqi.lab.inventory;

import java.util.concurrent.locks.ReentrantLock;

/** Explicit fair lock: first come, first served and interruptible, at the price of throughput. */
final class ReentrantLockInventory implements Inventory {
    private final ReentrantLock lock = new ReentrantLock(true);
    // Written only while holding the lock; volatile lets observers read it without queueing.
    private volatile int stock;

    ReentrantLockInventory(int initialStock) {
        this.stock = initialStock;
    }

    @Override
    public boolean tryReserve(ReservationProbe probe) throws InterruptedException {
        probe.lockWaiting();
        lock.lockInterruptibly();
        try {
            probe.lockAcquired();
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
            lock.unlock();
        }
    }

    @Override
    public int remaining() {
        return stock;
    }
}
