<h1 align="center">Java Concurrency Visual Lab</h1>

<p align="center">
  <b>100 units, 2,100 buyers. How many get sold?</b><br>
  Java 21 · Spring Boot · PostgreSQL · React
</p>

<p align="center">
  <a href="https://arroziqi.github.io/java-concurrency-visual-lab/"><b>▶ Open the live demo</b></a>
  &nbsp;·&nbsp;
  <a href="docs/concurrency.md">Findings</a>
  &nbsp;·&nbsp;
  <a href="docs/architecture.md">Architecture</a>
  &nbsp;·&nbsp;
  <a href="docs/decisions.md">Decisions</a>
</p>

![Without protection the lab sells far more than 100 units; with synchronized it sells exactly 100](docs/images/demo.gif)

## In 30 seconds

| | |
|---|---|
| **Problem** | Many buyers, little stock. Check-then-act code sells the same unit to several people, and no error is raised. |
| **What I built** | A lab that reproduces the bug with real threads and compares **nine strategies**: four inside one JVM, five in PostgreSQL. |
| **Key finding** | A JVM lock sells exactly 100 on one instance and **197 on two**. The bug passes every single-server test. |
| **What I would ship** | One conditional `UPDATE … WHERE stock > 0`, with an idempotency key in the same transaction. |
| **Proof** | 35 backend tests, 9 of them on two application instances sharing a real PostgreSQL, and 32 frontend tests. |

## Results

2,100 HTTP requests for 100 units, two instances, one PostgreSQL:

| Strategy | Units sold | |
| --- | ---: | --- |
| Read, then write | 2,085 | lost updates |
| JVM lock | 197 | each instance has its own lock |
| `SELECT … FOR NO KEY UPDATE` | 100 | correct |
| Version column + retry | 100 | correct |
| Conditional `UPDATE` | 100 | correct, highest throughput of the correct ones |

Throughput, latency, the in-memory comparison and how each number was measured are in
[Findings](docs/concurrency.md).

## Where to look in the code

| If you want to see | Open |
| --- | --- |
| The bug and three in-memory fixes | [`inventory/`](backend/src/main/java/dev/arroziqi/lab/inventory) |
| Transactions, row locks, idempotency | [`CheckoutService`](backend/src/main/java/dev/arroziqi/lab/checkout/CheckoutService.java), [`CheckoutRepository`](backend/src/main/java/dev/arroziqi/lab/checkout/CheckoutRepository.java) |
| Tests that force a race instead of hoping for one | [`InventoryStrategyTest`](backend/src/test/java/dev/arroziqi/lab/inventory/InventoryStrategyTest.java) |
| Two instances against one database | [`CheckoutIT`](backend/src/test/java/dev/arroziqi/lab/checkout/CheckoutIT.java) |
| Back-pressure between workers and browsers | [`SimulationRun`](backend/src/main/java/dev/arroziqi/lab/simulation/SimulationRun.java), [`SimulationStream`](backend/src/main/java/dev/arroziqi/lab/simulation/SimulationStream.java) |

## Run it

Everything, with Docker:

```bash
docker compose up --build
```

Only the visual lab, with JDK 21, Maven and Node 22 (no database):

```bash
cd backend && mvn spring-boot:run
```

```bash
cd frontend && npm ci && npm run dev
```

Then open http://localhost:5173.

## Test and measure

```bash
cd backend && mvn verify
```

`mvn verify` starts PostgreSQL through Testcontainers, or uses `LAB_DB_URL` if it is set.
`mvn test` needs neither. To repeat the two-instance experiment, point `LAB_DB_URL` at a database and run:

```bash
(cd backend && mvn package -DskipTests) && scripts/two-instances.sh
```

## How AI was used

I ran this project the way I would run a small team: I set the problem, the scope and the rules, AI
agents did much of the implementation, and nothing counted as done without evidence.

| Practice | In this repository |
| --- | --- |
| **Contracts before code** | [AGENTS.md](AGENTS.md) names the source of truth for each interface and the rules no agent may change silently |
| **Work split by ownership** | [HANDOFF.md](HANDOFF.md) gives every task its files, dependencies and required proof, so another agent can continue without re-reading the project |
| **Scope held on purpose** | One problem, explored in depth. Kafka, Kubernetes and a Redis lock were [rejected](docs/decisions.md), with the reason written down |
| **Claims must be reproduced** | Performance numbers come from [recorded results](docs/results). The `FOR UPDATE` deadlock was confirmed by putting the bug back and watching the test fail |
| **Output is audited, not trusted** | An audit of the first version found a dashboard reporting 2,458 of 2,100 requests. The fix became a rule and a test |

*AGENTS.md and HANDOFF.md are working documents, written in Indonesian.*

## Scope

This is a lab about one problem. It has no login, payment or cart, and its `reset` endpoint deletes
data. GitHub Pages cannot run a JVM, so the live demo replays recorded runs of the Java engine. If you
enter your own numbers there, it switches to a browser simulation and says so. Run it locally to try
any workload on real threads.
