package dev.arroziqi.lab.api;

import dev.arroziqi.lab.engine.SimulationEngine;
import dev.arroziqi.lab.engine.SimulationSnapshot;
import dev.arroziqi.lab.event.SimulationEvent;
import dev.arroziqi.lab.event.SimulationEventPublisher;
import dev.arroziqi.lab.model.SimulationConfig;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

@RestController
@RequestMapping("/api/simulations")
@CrossOrigin(origins = "http://localhost:5173")
public class SimulationController {
    private final SimulationEngine engine;
    private final SimulationEventPublisher publisher;
    private final AtomicLong connectionSequence = new AtomicLong();

    public SimulationController(SimulationEngine engine, SimulationEventPublisher publisher) {
        this.engine = engine;
        this.publisher = publisher;
    }

    @PostMapping
    public SimulationSnapshot start(@Valid @RequestBody SimulationConfig config) {
        return engine.start(config);
    }

    @GetMapping("/current")
    public SimulationSnapshot current() { return engine.snapshot(); }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events() {
        SseEmitter emitter = publisher.subscribe();
        try {
            emitter.send(SseEmitter.event().name("connected").id("connection-" + connectionSequence.incrementAndGet())
                    .data(new SimulationEvent(0, "connection", "CONNECTED", null, Thread.currentThread().getName(),
                            "Connected to Java simulation event stream", null, Instant.now())));
        } catch (Exception exception) {
            emitter.completeWithError(exception);
        }
        return emitter;
    }
}
