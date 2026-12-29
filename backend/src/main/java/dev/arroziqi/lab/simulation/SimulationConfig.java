package dev.arroziqi.lab.simulation;

import dev.arroziqi.lab.inventory.StrategyType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SimulationConfig(
        @NotNull StrategyType strategy,
        @Min(1) @Max(10_000) int requests,
        @Min(1) @Max(1_000) int stock,
        @Min(1) @Max(64) int threads,
        @Min(0) @Max(100) int workDelayMillis) {
}
