package dev.arroziqi.lab.simulation;

import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Batches events into frames and fans them out over SSE from a single thread, so workers never
 * wait for the network. A run of 2,100 requests is about 15,000 events but only ~200 messages.
 */
@Component
public class SimulationStream {
    static final String FRAME_EVENT = "frame";
    private static final long FRAME_INTERVAL_MILLIS = 25;

    private final SimulationEngine engine;
    private final Set<SseEmitter> clients = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService publisher =
            Executors.newSingleThreadScheduledExecutor(task -> new Thread(task, "sse-publisher"));

    public SimulationStream(SimulationEngine engine) {
        this.engine = engine;
        publisher.scheduleWithFixedDelay(this::publishFrame, FRAME_INTERVAL_MILLIS, FRAME_INTERVAL_MILLIS,
                TimeUnit.MILLISECONDS);
    }

    public SseEmitter subscribe() {
        SseEmitter client = new SseEmitter(0L);
        client.onCompletion(() -> clients.remove(client));
        client.onTimeout(() -> clients.remove(client));
        client.onError(error -> clients.remove(client));
        // Registered on the publisher thread, so the first snapshot cannot overtake a frame.
        publisher.execute(() -> {
            clients.add(client);
            send(client, new SimulationFrame(0, engine.snapshot().orElse(null), List.of()));
        });
        return client;
    }

    private void publishFrame() {
        engine.drainFrame()
                .filter(frame -> !frame.events().isEmpty())
                .ifPresent(frame -> clients.forEach(client -> send(client, frame)));
    }

    private void send(SseEmitter client, SimulationFrame frame) {
        try {
            client.send(SseEmitter.event().name(FRAME_EVENT).data(frame));
        } catch (IOException | IllegalStateException exception) {
            clients.remove(client);
            client.completeWithError(exception);
        }
    }

    /**
     * Runs before the web server's graceful shutdown, which would otherwise wait 30 seconds for the
     * open SSE responses. {@code @PreDestroy} is too late for that.
     */
    @EventListener(ContextClosedEvent.class)
    void shutdown() {
        publisher.shutdownNow();
        clients.forEach(SseEmitter::complete);
    }
}
