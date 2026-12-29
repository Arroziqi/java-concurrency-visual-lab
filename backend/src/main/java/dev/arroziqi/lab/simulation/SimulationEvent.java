package dev.arroziqi.lab.simulation;

/**
 * @param request 1-based reservation number, null for run-level events
 * @param worker  1-based worker number, null for run-level events
 * @param stock   the stock value this step read or wrote, null when the step does not touch it
 */
public record SimulationEvent(long sequence, EventType type, Integer request, Integer worker, Integer stock) {
}
