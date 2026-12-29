package dev.arroziqi.lab.simulation;

import dev.arroziqi.lab.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

/** State of one run: the contested inventory, the counters and the bounded event buffer. */
final class SimulationRun {
    static final int EVENT_BUFFER_CAPACITY = 50_000;

    final SimulationConfig config;
    final Inventory inventory;
    final AtomicInteger completed = new AtomicInteger();
    final AtomicInteger successful = new AtomicInteger();
    final AtomicInteger rejected = new AtomicInteger();
    final AtomicInteger conflicts = new AtomicInteger();
    final AtomicInteger activeWorkers = new AtomicInteger();
    volatile SimulationStatus status = SimulationStatus.RUNNING;

    private final String id = UUID.randomUUID().toString();
    private final long startedAt = System.nanoTime();
    private final BlockingQueue<SimulationEvent> events = new ArrayBlockingQueue<>(EVENT_BUFFER_CAPACITY);
    private long sequence;
    private volatile long droppedEvents;

    SimulationRun(SimulationConfig config) {
        this.config = config;
        this.inventory = config.strategy().create(config.stock());
    }

    /**
     * Numbering and buffering share one monitor so sequence order equals buffer order. A full
     * buffer drops the event and counts it: a slow viewer must never slow the workers down.
     */
    synchronized void record(EventType type, Integer request, Integer worker, Integer stock) {
        sequence++;
        if (!events.offer(new SimulationEvent(sequence, type, request, worker, stock))) {
            droppedEvents++;
        }
    }

    SimulationFrame drainFrame() {
        List<SimulationEvent> drained = new ArrayList<>();
        events.drainTo(drained);
        return new SimulationFrame((System.nanoTime() - startedAt) / 1_000_000, snapshot(), drained);
    }

    SimulationSnapshot snapshot() {
        int sold = successful.get();
        return new SimulationSnapshot(id, status, config, completed.get(), sold, rejected.get(),
                Math.max(0, sold - config.stock()), conflicts.get(), inventory.remaining(),
                activeWorkers.get(), droppedEvents);
    }
}
