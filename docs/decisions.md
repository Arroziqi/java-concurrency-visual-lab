# Decisions

[← README](../README.md) · [Architecture](architecture.md) · [Concurrency](concurrency.md)

| # | Decision | Why | What it costs |
| --- | --- | --- | --- |
| 1 | **Ship the broken version next to the fixes** | A correct result alone proves nothing. The bug has to be visible first | An `UNSAFE` option that must never look like advice |
| 2 | **Totals come from the server snapshot, never from counting events** | The first version did both and finished at 2,458 of 2,100 requests | Every frame repeats the totals |
| 3 | **Bounded event buffer that drops and counts** | An unbounded queue trades a slow browser for an out-of-memory server | The log may have gaps; the totals cannot |
| 4 | **Observation goes through a probe interface** | The benchmark passes a no-op probe, so it measures the lock and not the visualisation | One extra parameter |
| 5 | **PostgreSQL behind a profile** | The visual lab starts with only a JDK | Two ways to run the application |
| 6 | **Plain SQL with `JdbcClient`, no JPA** | The lock modes are the subject; they should be readable in the code | Row mapping by hand |
| 7 | **Idempotency key as a unique constraint in the same transaction** | The database settles races between retries, with no second store to keep in sync | Keys are kept until someone removes them |
| 8 | **The public demo replays recorded runs** | GitHub Pages cannot run a JVM, and the default story should be real evidence | One recorded workload |
| 9 | **Custom workloads on the public demo run in a labelled browser simulation** | Visitors want to try their own numbers without installing Java | The rules exist twice. Tests hold the model to the same invariants, and the page never presents it as JVM output |
| 10 | **No Redis lock, Kafka or Kubernetes** | One conditional `UPDATE` solves this problem. More parts would hide it | Does not cover stock spread over several databases |
