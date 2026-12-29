package dev.arroziqi.lab.benchmark;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import dev.arroziqi.lab.inventory.Inventory;
import dev.arroziqi.lab.inventory.ReservationProbe;
import dev.arroziqi.lab.inventory.StrategyType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Compares the in-memory strategies without events, so the visualisation does not distort them.
 *
 * <p>This is a coarse harness, not JMH: read the results as orders of magnitude on one machine.
 * Usage: {@code StrategyBenchmark [output.json]}
 */
public final class StrategyBenchmark {
    private static final int REQUESTS = 100_000;
    private static final int STOCK = REQUESTS / 2;
    private static final int WARMUP_ROUNDS = 5;
    private static final int MEASURED_ROUNDS = 9;
    private static final int[] THREAD_COUNTS = {1, 20};

    /** Medians over the measured rounds, except {@code maxOversold}. */
    public record Result(StrategyType strategy, int threads, long reservationsPerSecond,
                         long p50Nanos, long p95Nanos, int maxOversold) {
    }

    public record Report(String java, String os, int processors, int requests, int stock, int rounds,
                         List<Result> results) {
    }

    private record Round(long nanos, long p50, long p95, int oversold) {
    }

    private StrategyBenchmark() {
    }

    public static void main(String[] args) throws Exception {
        List<Result> results = new ArrayList<>();
        System.out.printf("%-16s %8s %14s %10s %10s %10s%n", "strategy", "threads", "reserve/s", "p50 ns", "p95 ns", "oversold");
        for (int threads : THREAD_COUNTS) {
            for (StrategyType strategy : StrategyType.values()) {
                Result result = measure(strategy, threads);
                results.add(result);
                System.out.printf("%-16s %8d %,14d %,10d %,10d %,10d%n", strategy, threads,
                        result.reservationsPerSecond(), result.p50Nanos(), result.p95Nanos(), result.maxOversold());
            }
        }
        if (args.length > 0) {
            Report report = new Report(Runtime.version().toString(),
                    System.getProperty("os.name") + " " + System.getProperty("os.arch"),
                    Runtime.getRuntime().availableProcessors(), REQUESTS, STOCK, MEASURED_ROUNDS, results);
            new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(Path.of(args[0]).toFile(), report);
        }
    }

    private static Result measure(StrategyType strategy, int threads) throws Exception {
        List<Round> rounds = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < WARMUP_ROUNDS + MEASURED_ROUNDS; i++) {
                Round round = runRound(pool, strategy.create(STOCK), threads);
                if (i >= WARMUP_ROUNDS) {
                    rounds.add(round);
                }
            }
        }
        long nanos = median(rounds.stream().mapToLong(Round::nanos).toArray());
        return new Result(strategy, threads, REQUESTS * 1_000_000_000L / nanos,
                median(rounds.stream().mapToLong(Round::p50).toArray()),
                median(rounds.stream().mapToLong(Round::p95).toArray()),
                rounds.stream().mapToInt(Round::oversold).max().orElseThrow());
    }

    private static Round runRound(ExecutorService pool, Inventory inventory, int threads) throws Exception {
        int perThread = REQUESTS / threads;
        long[] latencies = new long[perThread * threads];
        CyclicBarrier start = new CyclicBarrier(threads + 1);
        List<Future<Integer>> workers = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            int offset = t * perThread;
            workers.add(pool.submit(() -> {
                start.await();
                int sold = 0;
                for (int i = 0; i < perThread; i++) {
                    long before = System.nanoTime();
                    if (inventory.tryReserve(ReservationProbe.NONE)) {
                        sold++;
                    }
                    latencies[offset + i] = System.nanoTime() - before;
                }
                return sold;
            }));
        }
        start.await();
        long startedAt = System.nanoTime();
        int sold = 0;
        for (Future<Integer> worker : workers) {
            sold += worker.get();
        }
        long nanos = System.nanoTime() - startedAt;
        Arrays.sort(latencies);
        return new Round(nanos, latencies[latencies.length / 2], latencies[(int) (latencies.length * 0.95)],
                Math.max(0, sold - STOCK));
    }

    private static long median(long[] values) {
        Arrays.sort(values);
        return values[values.length / 2];
    }
}
