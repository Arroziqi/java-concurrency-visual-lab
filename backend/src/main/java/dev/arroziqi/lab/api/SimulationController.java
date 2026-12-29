package dev.arroziqi.lab.api;

import dev.arroziqi.lab.simulation.SimulationConfig;
import dev.arroziqi.lab.simulation.SimulationEngine;
import dev.arroziqi.lab.simulation.SimulationSnapshot;
import dev.arroziqi.lab.simulation.SimulationStream;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/simulations")
public class SimulationController {
    private final SimulationEngine engine;
    private final SimulationStream stream;

    public SimulationController(SimulationEngine engine, SimulationStream stream) {
        this.engine = engine;
        this.stream = stream;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public SimulationSnapshot start(@Valid @RequestBody SimulationConfig config) {
        return engine.start(config);
    }

    /** 204 until the first run has started. */
    @GetMapping("/current")
    public ResponseEntity<SimulationSnapshot> current() {
        return engine.snapshot().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events() {
        return stream.subscribe();
    }
}
