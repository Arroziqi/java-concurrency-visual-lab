# Overselling, and what stops it

[← README](../README.md) · [Architecture](architecture.md) · [Decisions](decisions.md)

## The bug

```java
int available = stock;          // twenty threads read 100
if (available <= 0) return false;
stock = available - 1;          // twenty threads write 99
return true;                    // twenty units sold, the counter fell by one
```

This is a **lost update**. `volatile` does not help: it makes the write visible, not the sequence
atomic. The counter never goes below zero, so a `CHECK (stock >= 0)` constraint does not notice
either; an [integration test](../backend/src/test/java/dev/arroziqi/lab/checkout/CheckoutIT.java)
shows exactly that.

## Inside one JVM

100,000 reservations against 50,000 units, median of 9 rounds, no events
([raw data](results/in-memory.json)):

| Strategy | 1 thread | 20 threads | p95, 20 threads | Oversold |
| --- | ---: | ---: | ---: | ---: |
| No protection | 36.9 M/s | 13.0 M/s | 0.6 µs | **50,000** |
| `synchronized` | 31.0 M/s | 8.8 M/s | 0.8 µs | 0 |
| `ReentrantLock`, fair | 28.5 M/s | 0.5 M/s | 47.1 µs | 0 |
| Compare-and-set | 34.2 M/s | 5.7 M/s | 4.0 µs | 0 |

What I take from it:

- Without contention the choice hardly matters. Pick the simplest.
- The fair lock was about 18 times slower than `synchronized` under contention: every handover
  goes to the longest-waiting thread, which usually has to be woken up. Pay that only when order matters.
- Lock-free is not automatically faster. With 20 threads on one counter, compare-and-set lost to
  `synchronized` here because failed attempts are repeated work.

*Coarse harness, not JMH, on one 8-core laptop. Read it as orders of magnitude.*

## Across two instances

A JVM lock stops at the edge of the process. This sends 2,100 HTTP requests, 64 at a time, for 100
units, to one and then two real instances sharing one PostgreSQL
([script](../scripts/two-instances.sh), [raw data](results/postgres.json)):

| Strategy | Sold, 1 instance | Sold, 2 instances | req/s, 2 instances | p95 |
| --- | ---: | ---: | ---: | ---: |
| Read, then write | **1,034** | **2,085** | 1,081 | 112 ms |
| JVM lock | 100 | **197** | 1,700 | 54 ms |
| `SELECT … FOR NO KEY UPDATE` | 100 | 100 | 1,440 | 84 ms |
| Version column + retry | 100 | 100 | 1,511 | 94 ms |
| Conditional `UPDATE` | 100 | 100 | 2,719 | 56 ms |

*Sold is the worst of 3 rounds, the rest are medians. Clients, both instances and the database
shared one laptop, so two instances are not faster than one here; compare rows, not columns.*

The JVM lock is the dangerous row. It passes every test on one instance and fails on the day
somebody scales to two.

## Which one I would use

| Situation | Choice |
| --- | --- |
| "Take one if available" on a database row | Conditional `UPDATE … WHERE stock > 0`. One round trip, no read to go stale |
| The decision needs the row plus other logic | `SELECT … FOR NO KEY UPDATE`, in a short transaction |
| Conflicts are rare, or the user edits for minutes | Version column. Decide what happens when retries run out |
| State that lives in one process only | `synchronized`, or `ReentrantLock` when waiting must be timed or interruptible |

## Three details that bite

**`FOR UPDATE` deadlocks with a foreign key.** Inserting a reservation takes a `KEY SHARE` lock on
its product row. Two transactions that both hold it and then both ask for `FOR UPDATE` block each
other until PostgreSQL aborts one. `FOR NO KEY UPDATE` is compatible with `KEY SHARE`. Switching the query back to
`FOR UPDATE` makes PostgreSQL report `deadlock detected` and the integration test fail.

**The lock must outlive the commit.** `synchronized` inside a `@Transactional` method releases
before the commit, so the next thread reads the old stock. `CheckoutService` takes its JVM lock
outside the transaction.

**Retries must not buy twice.** A client that times out does not know whether it bought. The
idempotency key has a unique constraint and commits together with the stock change. When two requests
race with one key, PostgreSQL makes the second wait for the first and then return its answer.
