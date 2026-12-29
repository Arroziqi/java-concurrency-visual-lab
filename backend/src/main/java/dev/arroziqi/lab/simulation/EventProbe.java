package dev.arroziqi.lab.simulation;

import dev.arroziqi.lab.inventory.ReservationProbe;

/** Records each step of one reservation as an event and simulates the configured work. */
final class EventProbe implements ReservationProbe {
    private final SimulationRun run;
    private final int request;
    private final int worker;

    EventProbe(SimulationRun run, int request, int worker) {
        this.run = run;
        this.request = request;
        this.worker = worker;
    }

    void record(EventType type, Integer stock) {
        run.record(type, request, worker, stock);
    }

    @Override
    public void lockWaiting() {
        record(EventType.LOCK_WAITING, null);
    }

    @Override
    public void lockAcquired() {
        record(EventType.LOCK_ACQUIRED, null);
    }

    @Override
    public void lockReleasing() {
        record(EventType.LOCK_RELEASED, null);
    }

    @Override
    public void stockRead(int available) {
        record(EventType.STOCK_READ, available);
    }

    @Override
    public void stockUpdated(int remaining) {
        record(EventType.STOCK_UPDATED, remaining);
    }

    @Override
    public void updateConflicted(int expected) {
        run.conflicts.incrementAndGet();
        record(EventType.UPDATE_CONFLICTED, expected);
    }

    @Override
    public void work() throws InterruptedException {
        if (run.config.workDelayMillis() > 0) {
            Thread.sleep(run.config.workDelayMillis());
        }
    }
}
