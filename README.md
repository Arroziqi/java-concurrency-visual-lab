# Java Concurrency Visual Lab

A real-time Java concurrency experiment: 2,100 inventory reservation requests, 100 units of stock, 20 Java worker threads, and a fair `ReentrantLock`. The React UI visualizes events emitted by the Java process over Server-Sent Events (SSE).

## Expected result

- Successful reservations: **100**
- Rejected reservations: **2,000**
- Final stock: **0**
- Worker pool: **20**

The invariant is `0 <= remainingStock <= initialStock`, and `successfulReservations <= initialStock`.

## Architecture

- `backend/`: Java 21, Spring Boot MVC, `ExecutorService`, `ReentrantLock`, SSE publisher.
- `frontend/`: React, TypeScript, Framer Motion, live thread pool / inventory / event timeline.
- `POST /api/simulations`: start a run. Body: `{"requests":2100,"stock":100,"threads":20,"workDelayMillis":2}`.
- `GET /api/simulations/events`: SSE event stream (`simulation-event`).
- `GET /api/simulations/current`: current aggregate snapshot.

Each request runs on the fixed Java worker pool. The fair `ReentrantLock` protects the stock read-check-decrement critical section. The frontend does not calculate reservation outcomes; it renders backend events and snapshots.

## Run locally

Requirements: JDK 21, Maven 3.9+, Node.js 20+.

Terminal 1:

```bash
cd backend
mvn spring-boot:run
```

Terminal 2:

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173 and click **Run Simulation**.

## Run tests

```bash
cd backend
mvn test
```

## Run with Docker

```bash
docker compose up --build
```

Open http://localhost:5173.

## Event types

`SIMULATION_STARTED`, `REQUESTS_SUBMITTED`, `THREAD_STARTED`, `LOCK_WAITING`, `LOCK_ACQUIRED`, `STOCK_READ`, `STOCK_UPDATED`, `RESERVATION_CREATED`, `RESERVATION_REJECTED`, `LOCK_RELEASED`, `REQUEST_COMPLETED`, `SIMULATION_COMPLETED`.

## Engineering notes / limitations

- `ReentrantLock` is process-local. It does not coordinate multiple application instances; a distributed deployment needs database-level concurrency control or a distributed coordination mechanism.
- This demo keeps one in-memory run and does not persist reservations. It is an educational concurrency engine, not a production checkout service.
- Events are emitted from worker threads. Sequence assignment and publication are serialized per run to keep event IDs ordered for the SSE consumer.
- The lock is fair to make queueing behavior easier to inspect; fairness can reduce throughput and is not automatically the best production choice.
- The test asserts the core invariant and expected totals for the requested configuration.
