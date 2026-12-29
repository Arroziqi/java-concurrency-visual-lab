package dev.arroziqi.lab.simulation;

/** Aggregates counted by the engine. Clients display these and never derive totals from events. */
public record SimulationSnapshot(
        String runId,
        SimulationStatus status,
        SimulationConfig config,
        int completed,
        int successful,
        int rejected,
        int oversold,
        int conflicts,
        int remainingStock,
        int activeWorkers,
        long droppedEvents) {
}
