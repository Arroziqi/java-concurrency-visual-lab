package dev.arroziqi.lab.engine;

import dev.arroziqi.lab.event.SimulationEvent;
import dev.arroziqi.lab.event.SimulationEventPublisher;
import dev.arroziqi.lab.model.SimulationConfig;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class SimulationEngine implements AutoCloseable {
    private final SimulationEventPublisher publisher;
    private final ExecutorService orchestration = Executors.newSingleThreadExecutor(r -> new Thread(r, "simulation-orchestrator"));
    private volatile RunState current;

    public SimulationEngine(SimulationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @PreDestroy
    @Override
    public void close() {
        orchestration.shutdownNow();
    }

    public synchronized SimulationSnapshot start(SimulationConfig config) {
        if (current != null && "RUNNING".equals(current.status)) {
            throw new IllegalStateException("A simulation is already running");
        }
        RunState run = new RunState(config);
        current = run;
        emit(run, "SIMULATION_STARTED", null, "Simulation started: " + config.requests() + " requests, " + config.threads() + " workers", run.stock.get());
        orchestration.submit(() -> execute(run));
        return snapshot(run);
    }

    public SimulationSnapshot snapshot() {
        RunState run = current;
        if (run == null) return null;
        return snapshot(run);
    }

    private SimulationSnapshot snapshot(RunState run) {
        return new SimulationSnapshot(run.id, run.status, run.config.requests(), run.completed.get(),
                run.successful.get(), run.rejected.get(), run.stock.get(), run.activeWorkers.get(), run.config.threads());
    }

    private void execute(RunState run) {
        ExecutorService workers = Executors.newFixedThreadPool(run.config.threads(), new NamedThreadFactory());
        CompletionService<Void> completion = new ExecutorCompletionService<>(workers);
        try {
            for (int i = 1; i <= run.config.requests(); i++) {
                final int requestNumber = i;
                completion.submit(() -> {
                    processRequest(run, requestNumber);
                    return null;
                });
                if (i == 1 || i % 100 == 0 || i == run.config.requests()) {
                    emit(run, "REQUESTS_SUBMITTED", null, "Submitted " + i + " / " + run.config.requests() + " requests", run.stock.get());
                }
            }
            for (int i = 0; i < run.config.requests(); i++) completion.take().get();
            run.status = "COMPLETED";
            emit(run, "SIMULATION_COMPLETED", null,
                    "Completed. Successful=" + run.successful.get() + ", rejected=" + run.rejected.get() + ", remaining stock=" + run.stock.get(), run.stock.get());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            run.status = "INTERRUPTED";
            emit(run, "SIMULATION_INTERRUPTED", null, "Simulation interrupted", run.stock.get());
        } catch (ExecutionException exception) {
            run.status = "FAILED";
            emit(run, "SIMULATION_FAILED", null, "Worker failed: " + exception.getCause(), run.stock.get());
        } finally {
            workers.shutdownNow();
        }
    }

    private void processRequest(RunState run, int number) throws InterruptedException {
        String requestId = "REQ-%04d".formatted(number);
        String threadName = Thread.currentThread().getName();
        run.activeWorkers.incrementAndGet();
        emit(run, "THREAD_STARTED", requestId, threadName + " started " + requestId, run.stock.get());
        boolean acquired = false;
        try {
            emit(run, "LOCK_WAITING", requestId, threadName + " waiting for inventory lock", run.stock.get());
            run.lock.lockInterruptibly();
            acquired = true;
            emit(run, "LOCK_ACQUIRED", requestId, threadName + " acquired inventory lock", run.stock.get());
            int available = run.stock.get();
            emit(run, "STOCK_READ", requestId, "Read available stock: " + available, available);
            if (run.config.workDelayMillis() > 0) Thread.sleep(run.config.workDelayMillis());
            if (available > 0) {
                run.stock.decrementAndGet();
                run.successful.incrementAndGet();
                emit(run, "STOCK_UPDATED", requestId, "Stock decremented atomically inside lock", run.stock.get());
                emit(run, "RESERVATION_CREATED", requestId, requestId + " reserved successfully", run.stock.get());
            } else {
                run.rejected.incrementAndGet();
                emit(run, "RESERVATION_REJECTED", requestId, requestId + " rejected: insufficient stock", 0);
            }
        } finally {
            if (acquired) {
                run.lock.unlock();
                emit(run, "LOCK_RELEASED", requestId, threadName + " released inventory lock", run.stock.get());
            }
            run.completed.incrementAndGet();
            run.activeWorkers.decrementAndGet();
            emit(run, "REQUEST_COMPLETED", requestId, requestId + " completed", run.stock.get());
        }
    }

    private void emit(RunState run, String type, String requestId, String message, Integer stock) {
        // Keep sequence assignment and publication in one critical section so SSE consumers
        // observe monotonically increasing event IDs even when many workers emit concurrently.
        synchronized (run) {
            publisher.publish(new SimulationEvent(run.sequence.incrementAndGet(), run.id, type, requestId,
                    Thread.currentThread().getName(), message, stock, Instant.now()));
        }
    }

    private static final class RunState {
        final String id = UUID.randomUUID().toString();
        final SimulationConfig config;
        final AtomicInteger stock;
        final AtomicInteger completed = new AtomicInteger();
        final AtomicInteger successful = new AtomicInteger();
        final AtomicInteger rejected = new AtomicInteger();
        final AtomicInteger activeWorkers = new AtomicInteger();
        final AtomicLong sequence = new AtomicLong();
        final ReentrantLock lock = new ReentrantLock(true);
        volatile String status = "RUNNING";
        RunState(SimulationConfig config) { this.config = config; this.stock = new AtomicInteger(config.stock()); }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final AtomicInteger index = new AtomicInteger();
        @Override public Thread newThread(Runnable task) {
            return new Thread(task, "inventory-worker-" + index.incrementAndGet());
        }
    }
}
