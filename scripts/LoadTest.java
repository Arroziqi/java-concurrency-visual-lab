import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Sells 100 units to 2,100 HTTP requests, once per database strategy, on one and on two instances.
 * Usage: java scripts/LoadTest.java http://localhost:8081,http://localhost:8082 [output.json]
 */
public class LoadTest {
    static final int REQUESTS = 2_100;
    static final int STOCK = 100;
    static final int IN_FLIGHT = 64;
    static final int ROUNDS = 3;
    static final List<String> STRATEGIES = List.of("NAIVE", "JVM_LOCK", "PESSIMISTIC", "OPTIMISTIC", "ATOMIC_UPDATE");
    static final HttpClient HTTP = HttpClient.newHttpClient();

    record Reply(int status, long millis) {
    }

    /** Medians over the rounds, except {@code sold} and {@code gaveUp}, which keep the worst round. */
    record Summary(String strategy, int instances, int sold, int gaveUp, long perSecond, long p50, long p95) {
        String toJson() {
            return """
                    {"strategy": "%s", "instances": %d, "sold": %d, "oversold": %d, "gaveUp": %d, \
                    "requestsPerSecond": %d, "p50Millis": %d, "p95Millis": %d}"""
                    .formatted(strategy, instances, sold, Math.max(0, sold - STOCK), gaveUp, perSecond, p50, p95);
        }
    }

    record Round(int sold, int gaveUp, long perSecond, long p50, long p95) {
    }

    public static void main(String[] args) throws Exception {
        List<String> instances = List.of(args[0].split(","));
        Map<String, List<Round>> rounds = new LinkedHashMap<>();
        // Rounds are interleaved so that JIT warm-up and background noise hit every strategy alike.
        for (int round = 0; round <= ROUNDS; round++) {
            for (int count = 1; count <= instances.size(); count++) {
                for (String strategy : STRATEGIES) {
                    Round result = run(instances.subList(0, count), strategy);
                    if (round > 0) { // round 0 is the warm-up
                        rounds.computeIfAbsent(strategy + " " + count, key -> new ArrayList<>()).add(result);
                    }
                }
            }
        }

        List<Summary> summaries = new ArrayList<>();
        rounds.forEach((key, results) -> summaries.add(summarise(key.split(" "), results)));
        System.out.printf("%-14s %9s %6s %9s %8s %7s %7s%n",
                "strategy", "instances", "sold", "gave up", "req/s", "p50 ms", "p95 ms");
        for (Summary s : summaries) {
            System.out.printf("%-14s %9d %6d %9d %8d %7d %7d%n",
                    s.strategy(), s.instances(), s.sold(), s.gaveUp(), s.perSecond(), s.p50(), s.p95());
        }
        if (args.length > 1) {
            Files.writeString(Path.of(args[1]), """
                    {
                      "requests": %d,
                      "stock": %d,
                      "inFlight": %d,
                      "rounds": %d,
                      "results": [
                        %s
                      ]
                    }
                    """.formatted(REQUESTS, STOCK, IN_FLIGHT, ROUNDS,
                    summaries.stream().map(Summary::toJson).collect(Collectors.joining(",\n    "))));
        }
    }

    static Summary summarise(String[] key, List<Round> rounds) {
        return new Summary(key[0], Integer.parseInt(key[1]),
                rounds.stream().mapToInt(Round::sold).max().orElseThrow(),
                rounds.stream().mapToInt(Round::gaveUp).max().orElseThrow(),
                median(rounds, Round::perSecond), median(rounds, Round::p50), median(rounds, Round::p95));
    }

    static long median(List<Round> rounds, ToLongFunction<Round> value) {
        return rounds.stream().mapToLong(value).sorted().toArray()[rounds.size() / 2];
    }

    static Round run(List<String> instances, String strategy) throws Exception {
        post(instances.getFirst() + "/api/products/1/reset?stock=" + STOCK, null);
        Semaphore inFlight = new Semaphore(IN_FLIGHT);
        List<Future<Reply>> replies = new ArrayList<>();
        long startedAt = System.nanoTime();
        try (var clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < REQUESTS; i++) {
                String url = instances.get(i % instances.size()) + "/api/products/1/reservations?strategy=" + strategy;
                replies.add(clients.submit(() -> {
                    inFlight.acquire();
                    try {
                        long before = System.nanoTime();
                        int status = post(url, UUID.randomUUID().toString()).statusCode();
                        return new Reply(status, (System.nanoTime() - before) / 1_000_000);
                    } finally {
                        inFlight.release();
                    }
                }));
            }
        }
        double seconds = (System.nanoTime() - startedAt) / 1e9;

        long[] millis = new long[REQUESTS];
        int gaveUp = 0;
        for (int i = 0; i < REQUESTS; i++) {
            Reply reply = replies.get(i).get();
            millis[i] = reply.millis();
            if (reply.status() == 503) {
                gaveUp++;
            } else if (reply.status() != 201 && reply.status() != 409) {
                throw new IllegalStateException(strategy + " answered " + reply.status());
            }
        }
        Arrays.sort(millis);
        return new Round(confirmed(instances.getFirst()), gaveUp, Math.round(REQUESTS / seconds),
                millis[REQUESTS / 2], millis[(int) (REQUESTS * 0.95)]);
    }

    static HttpResponse<String> post(String url, String idempotencyKey) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).POST(HttpRequest.BodyPublishers.noBody());
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Counted by the database, not from the replies. */
    static int confirmed(String instance) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(instance + "/api/products/1/stock")).build();
        Matcher matcher = Pattern.compile("\"confirmed\":(\\d+)")
                .matcher(HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body());
        if (!matcher.find()) {
            throw new IllegalStateException("No confirmed count in the stock report");
        }
        return Integer.parseInt(matcher.group(1));
    }
}
