package dev.arroziqi.lab.engine;

import dev.arroziqi.lab.event.SimulationEventPublisher;
import dev.arroziqi.lab.model.SimulationConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimulationEngineTest {
    @Test
    void reentrantLockPreventsOversellingUnder2100ConcurrentRequests() throws Exception {
        SimulationEngine engine = new SimulationEngine(new SimulationEventPublisher());
        try {
            engine.start(new SimulationConfig(2_100, 100, 20, 0));
            long deadline = System.currentTimeMillis() + 15_000;
            SimulationSnapshot snapshot;
            do {
                Thread.sleep(25);
                snapshot = engine.snapshot();
            } while (snapshot.status().equals("RUNNING") && System.currentTimeMillis() < deadline);
            assertEquals("COMPLETED", snapshot.status());
            assertEquals(2_100, snapshot.completedRequests());
            assertEquals(100, snapshot.successfulReservations());
            assertEquals(2_000, snapshot.rejectedReservations());
            assertEquals(0, snapshot.remainingStock());
            assertTrue(snapshot.remainingStock() >= 0);
        } finally {
            engine.close();
        }
    }
}
