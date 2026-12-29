package dev.arroziqi.lab.engine;

public record SimulationSnapshot(
        String runId,
        String status,
        int totalRequests,
        int completedRequests,
        int successfulReservations,
        int rejectedReservations,
        int remainingStock,
        int activeWorkers,
        int poolSize
) {}
