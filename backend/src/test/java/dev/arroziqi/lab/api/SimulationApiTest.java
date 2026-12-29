package dev.arroziqi.lab.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Black-box tests over real HTTP, including the SSE stream. No database is configured. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Timeout(30)
class SimulationApiTest {
    @LocalServerPort
    private int port;
    @Autowired
    private ObjectMapper json;
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @Order(1)
    void currentIsEmptyBeforeTheFirstRun() throws Exception {
        assertThat(get("/api/simulations/current").statusCode()).isEqualTo(204);
    }

    @Test
    @Order(2)
    void invalidConfigurationExplainsEachField() throws Exception {
        HttpResponse<String> response = start("REENTRANT_LOCK", 10, 0, 500);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("content-type")).hasValue("application/problem+json");
        JsonNode errors = json.readTree(response.body()).get("errors");
        assertThat(errors.has("threads")).isTrue();
        assertThat(errors.has("workDelayMillis")).isTrue();
    }

    @Test
    @Order(2)
    void unknownStrategyIsABadRequest() throws Exception {
        assertThat(start("MAGIC", 10, 1, 0).statusCode()).isEqualTo(400);
    }

    @Test
    @Order(3)
    void streamsFramesUntilTheRunCompletesAndRejectsAParallelRun() throws Exception {
        HttpResponse<Stream<String>> stream = http.send(request("/api/simulations/events").build(),
                HttpResponse.BodyHandlers.ofLines());
        try (Stream<String> lines = stream.body()) {
            assertThat(start("REENTRANT_LOCK", 300, 20, 1).statusCode()).isEqualTo(202);
            assertThat(start("REENTRANT_LOCK", 300, 20, 1).statusCode()).isEqualTo(409);

            JsonNode last = lines.filter(line -> line.startsWith("data:"))
                    .map(line -> read(line.substring(5)))
                    .filter(frame -> "COMPLETED".equals(frame.at("/snapshot/status").asText()))
                    .findFirst().orElseThrow();

            assertThat(last.at("/snapshot/completed").asInt()).isEqualTo(300);
            assertThat(last.at("/snapshot/successful").asInt()).isEqualTo(100);
            assertThat(last.at("/snapshot/rejected").asInt()).isEqualTo(200);
        }
    }

    private JsonNode read(String value) {
        try {
            return json.readTree(value);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(request(path).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> start(String strategy, int requests, int threads, int delay) throws Exception {
        String body = """
                {"strategy":"%s","requests":%d,"stock":100,"threads":%d,"workDelayMillis":%d}
                """.formatted(strategy, requests, threads, delay);
        return http.send(request("/api/simulations").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }
}
