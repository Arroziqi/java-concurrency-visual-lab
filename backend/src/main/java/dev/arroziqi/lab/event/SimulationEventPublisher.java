package dev.arroziqi.lab.event;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

@Component
public class SimulationEventPublisher {
    private final Set<SseEmitter> clients = ConcurrentHashMap.newKeySet();
    private final BlockingQueue<SimulationEvent> eventQueue = new LinkedBlockingQueue<>();
    private final Thread dispatcher;

    public SimulationEventPublisher() {
        dispatcher = new Thread(this::dispatchLoop, "sse-event-dispatcher");
        dispatcher.setDaemon(true);
        dispatcher.start();
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        clients.add(emitter);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> clients.remove(emitter));
        emitter.onError(error -> clients.remove(emitter));
        return emitter;
    }

    // Workers enqueue immutable events; network I/O never runs on inventory worker threads.
    public void publish(SimulationEvent event) {
        eventQueue.offer(event);
    }

    private void dispatchLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                SimulationEvent event = eventQueue.take();
                for (SseEmitter client : clients) {
                    try {
                        client.send(SseEmitter.event().name("simulation-event")
                                .id(Long.toString(event.sequence())).data(event));
                    } catch (IOException | IllegalStateException exception) {
                        clients.remove(client);
                        client.completeWithError(exception);
                    }
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @PreDestroy
    void shutdown() {
        dispatcher.interrupt();
    }
}
