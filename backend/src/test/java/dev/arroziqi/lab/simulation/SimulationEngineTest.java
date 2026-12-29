package dev.arroziqi.lab.simulation;

import dev.arroziqi.lab.inventory.StrategyType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Timeout(30)
class SimulationEngineTest {
    private final SimulationEngine engine = new SimulationEngine();
    private final List<SimulationEvent> events = new ArrayList<>();

    @AfterEach
    void stop() {
        engine.shutdown();
    }

    @ParameterizedTest
    @EnumSource(value = StrategyType.class, names = "UNSAFE", mode = EnumSource.Mode.EXCLUDE)
    void safeRunSellsTheStockAndRejectsTheRest(StrategyType strategy) throws Exception {
        SimulationSnapshot result = run(new SimulationConfig(strategy, 2_100, 100, 20, 0));

        assertThat(result.status()).isEqualTo(SimulationStatus.COMPLETED);
        assertThat(result.completed()).isEqualTo(2_100);
        assertThat(result.successful()).isEqualTo(100);
        assertThat(result.rejected()).isEqualTo(2_000);
        assertThat(result.oversold()).isZero();
        assertThat(result.remainingStock()).isZero();
        assertThat(result.activeWorkers()).isZero();
    }

    @Test
    void unsafeRunOversellsAndReportsIt() throws Exception {
        SimulationSnapshot result = run(new SimulationConfig(StrategyType.UNSAFE, 400, 100, 20, 1));

        assertThat(result.oversold()).isPositive().isEqualTo(result.successful() - 100);
        assertThat(result.completed()).isEqualTo(400);
    }

    @ParameterizedTest
    @EnumSource(value = StrategyType.class, names = {"SYNCHRONIZED", "REENTRANT_LOCK"})
    void eventStreamNeverShowsTwoLockOwners(StrategyType strategy) throws Exception {
        run(new SimulationConfig(strategy, 1_000, 100, 20, 0));

        Integer owner = null;
        for (SimulationEvent event : events) {
            if (event.type() == EventType.LOCK_ACQUIRED) {
                assertThat(owner).as("owner before event %d", event.sequence()).isNull();
                owner = event.worker();
            } else if (event.type() == EventType.LOCK_RELEASED) {
                assertThat(event.worker()).isEqualTo(owner);
                owner = null;
            }
        }
        assertThat(owner).isNull();
    }

    @Test
    void eventsAreNumberedWithoutGapsAndEndWithCompletion() throws Exception {
        SimulationSnapshot result = run(new SimulationConfig(StrategyType.REENTRANT_LOCK, 500, 50, 8, 0));

        assertThat(result.droppedEvents()).isZero();
        assertThat(events).extracting(SimulationEvent::sequence)
                .containsExactlyElementsOf(java.util.stream.LongStream.rangeClosed(1, events.size()).boxed().toList());
        assertThat(events.getLast().type()).isEqualTo(EventType.SIMULATION_COMPLETED);
    }

    @Test
    void slowViewerDropsEventsButNeverCorruptsTotals() throws Exception {
        SimulationSnapshot result = runWithoutDraining(new SimulationConfig(StrategyType.REENTRANT_LOCK, 10_000, 100, 20, 0));

        assertThat(result.droppedEvents()).isPositive();
        assertThat(result.completed()).isEqualTo(10_000);
        assertThat(result.successful()).isEqualTo(100);
    }

    @Test
    void refusesASecondRunWhileOneIsActive() {
        SimulationConfig slow = new SimulationConfig(StrategyType.REENTRANT_LOCK, 1_000, 100, 2, 20);
        engine.start(slow);
        assertThatThrownBy(() -> engine.start(slow)).isInstanceOf(SimulationAlreadyRunningException.class);
    }

    private SimulationSnapshot run(SimulationConfig config) throws InterruptedException {
        engine.start(config);
        while (true) {
            SimulationFrame frame = engine.drainFrame().orElseThrow();
            events.addAll(frame.events());
            if (!events.isEmpty() && events.getLast().type() == EventType.SIMULATION_COMPLETED) {
                return engine.snapshot().orElseThrow();
            }
            Thread.sleep(5);
        }
    }

    private SimulationSnapshot runWithoutDraining(SimulationConfig config) throws InterruptedException {
        engine.start(config);
        while (engine.snapshot().orElseThrow().status() == SimulationStatus.RUNNING) {
            Thread.sleep(5);
        }
        return engine.snapshot().orElseThrow();
    }
}
