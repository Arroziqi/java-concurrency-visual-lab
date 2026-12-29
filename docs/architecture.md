# Architecture

[← README](../README.md) · [Concurrency](concurrency.md) · [Decisions](decisions.md)

One Spring Boot application with two independent parts. The **visual lab** runs in memory and needs
no database. The **checkout** module appears only with the `postgres` profile.

```mermaid
flowchart LR
  UI["React UI"] -->|"POST /api/simulations"| API["api"]
  API --> ENG["simulation<br/>engine + run state"]
  ENG -->|"tryReserve(probe)"| INV["inventory<br/>4 strategies"]
  ENG -->|"bounded buffer"| STR["SSE publisher<br/>1 frame / 25 ms"]
  STR -->|"snapshot + events"| UI
  BEN["benchmark"] -->|"tryReserve(NONE)"| INV
  LT["LoadTest.java<br/>2,100 HTTP requests"] --> API
  API --> CHK["checkout<br/>5 strategies + idempotency"]
  CHK --> PG[("PostgreSQL")]
```

| Package | Responsibility | Knows about |
| --- | --- | --- |
| `inventory` | The four in-memory strategies. Plain Java, no Spring | nothing |
| `simulation` | Thread pool, counters, events, SSE frames | `inventory` |
| `benchmark` | Measures `inventory` without events | `inventory` |
| `checkout` | Reservations in PostgreSQL | nothing |
| `api` | HTTP, validation, RFC 9457 errors | `simulation`, `checkout` |

## From a worker thread to the screen

1. A worker calls `Inventory.tryReserve(probe)`. The probe turns each step into an event.
2. The run numbers the event and puts it in a buffer of 50,000. If the buffer is full the event is
   dropped **and counted**: a slow viewer never slows the workers.
3. A single publisher thread drains the buffer every 25 ms and sends one frame holding the new
   events and a snapshot of the totals. About 15,000 events become fewer than 200 messages.
4. The UI shows totals from the snapshot only. Events drive the worker cards and the log.

`LOCK_RELEASED` is recorded just *before* the real unlock. Recorded after it, the next owner's
`LOCK_ACQUIRED` could overtake it and the screen would show two owners. A test checks this.

## API

| Method | Path | Result |
| --- | --- | --- |
| `POST` | `/api/simulations` | `202`; `400` with a message per field; `409` while a run is active |
| `GET` | `/api/simulations/current` | `200`, or `204` before the first run |
| `GET` | `/api/simulations/events` | SSE stream of `frame` events |
| `POST` | `/api/products/{id}/reservations?strategy=` | `201` reserved, `409` sold out, `422` key reused for another product, `503` too much contention. Needs an `Idempotency-Key` header |
| `GET` | `/api/products/{id}/stock` | Stock and reservation counts |
| `POST` | `/api/products/{id}/reset?stock=` | Lab only: starts an experiment over |

## Known limits

- One simulation at a time, kept in memory.
- One publisher thread serves all viewers, so a stalled client can delay the others.
- There is no authentication, and `reset` deletes data. This is a lab, not a shop.
