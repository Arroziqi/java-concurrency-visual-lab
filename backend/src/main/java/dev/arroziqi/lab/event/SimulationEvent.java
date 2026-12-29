package dev.arroziqi.lab.event;

import java.time.Instant;

public record SimulationEvent(
        long sequence,
        String runId,
        String type,
        String requestId,
        String threadName,
        String message,
        Integer remainingStock,
        Instant timestamp
) {}
