package dev.arroziqi.lab.simulation;

public class SimulationAlreadyRunningException extends RuntimeException {
    public SimulationAlreadyRunningException() {
        super("A simulation is already running");
    }
}
