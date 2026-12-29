package dev.arroziqi.lab.simulation;

import java.util.List;

/** One SSE message: the events since the previous frame plus the authoritative totals. */
public record SimulationFrame(long elapsedMillis, SimulationSnapshot snapshot, List<SimulationEvent> events) {
}
