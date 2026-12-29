package dev.arroziqi.lab.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record SimulationConfig(
        @Min(1) @Max(100_000) int requests,
        @Min(1) @Max(100_000) int stock,
        @Min(1) @Max(256) int threads,
        int workDelayMillis
) {
    public SimulationConfig {
        if (workDelayMillis < 0 || workDelayMillis > 100) {
            throw new IllegalArgumentException("workDelayMillis must be between 0 and 100");
        }
    }

    public static SimulationConfig defaults() {
        return new SimulationConfig(2_100, 100, 20, 2);
    }
}
