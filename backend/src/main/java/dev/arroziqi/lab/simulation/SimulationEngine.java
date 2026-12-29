package dev.arroziqi.lab.simulation;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs one simulation at a time on its own fixed pool of platform threads. */
@Service
public class SimulationEngine {
    private static final Logger log = LoggerFactory.getLogger(SimulationEngine.class);

    private final ExecutorService orchestrator =
            Executors.newSingleThreadExecutor(task -> new Thread(task, "simulation-orchestrator"));
    private volatile SimulationRun current;

    public synchronized SimulationSnapshot start(SimulationConfig config) {
        if (current != null && current.status == SimulationStatus.RUNNING) {
            throw new SimulationAlreadyRunningException();
        }
        SimulationRun run = new SimulationRun(config);
        run.record(EventType.SIMULATION_STARTED, null, null, config.stock());
        current = run;
        orchestrator.execute(() -> execute(run));
        return run.snapshot();
    }

    public Optional<SimulationSnapshot> snapshot() {
        return Optional.ofNullable(current).map(SimulationRun::snapshot);
    }

    /** Takes the buffered events; only the stream publisher may call this. */
    Optional<SimulationFrame> drainFrame() {
        return Optional.ofNullable(current).map(SimulationRun::drainFrame);
    }

    private void execute(SimulationRun run) {
        ExecutorService workers = Executors.newFixedThreadPool(run.config.threads(), new WorkerThreadFactory());
        try {
            CompletionService<Void> tasks = new ExecutorCompletionService<>(workers);
            for (int i = 1; i <= run.config.requests(); i++) {
                int request = i;
                tasks.submit(() -> reserve(run, request), null);
            }
            for (int i = 0; i < run.config.requests(); i++) {
                tasks.take().get();
            }
            finish(run, SimulationStatus.COMPLETED, EventType.SIMULATION_COMPLETED);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            finish(run, SimulationStatus.INTERRUPTED, EventType.SIMULATION_INTERRUPTED);
        } catch (ExecutionException exception) {
            log.error("Simulation worker failed", exception.getCause());
            finish(run, SimulationStatus.FAILED, EventType.SIMULATION_FAILED);
        } finally {
            workers.shutdownNow();
        }
    }

    private void reserve(SimulationRun run, int request) {
        EventProbe probe = new EventProbe(run, request, ((WorkerThread) Thread.currentThread()).number);
        run.activeWorkers.incrementAndGet();
        probe.record(EventType.TASK_STARTED, null);
        try {
            if (run.inventory.tryReserve(probe)) {
                run.successful.incrementAndGet();
                probe.record(EventType.RESERVATION_CREATED, null);
            } else {
                run.rejected.incrementAndGet();
                probe.record(EventType.RESERVATION_REJECTED, null);
            }
            run.completed.incrementAndGet();
        } catch (InterruptedException exception) {
            // Shutdown: the reservation did not happen, so it is not counted as completed.
            Thread.currentThread().interrupt();
        } finally {
            run.activeWorkers.decrementAndGet();
            probe.record(EventType.TASK_COMPLETED, null);
        }
    }

    private void finish(SimulationRun run, SimulationStatus status, EventType event) {
        run.status = status;
        run.record(event, null, null, run.inventory.remaining());
    }

    @PreDestroy
    void shutdown() {
        orchestrator.shutdownNow();
    }

    private static final class WorkerThread extends Thread {
        private final int number;

        WorkerThread(Runnable task, int number) {
            super(task, "inventory-worker-" + number);
            this.number = number;
        }
    }

    private static final class WorkerThreadFactory implements ThreadFactory {
        private final AtomicInteger created = new AtomicInteger();

        @Override
        public Thread newThread(Runnable task) {
            return new WorkerThread(task, created.incrementAndGet());
        }
    }
}
