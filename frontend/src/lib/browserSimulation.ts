import type {
  EventType,
  SimulationConfig,
  SimulationEvent,
  SimulationFrame,
  SimulationSnapshot,
} from './types';

/**
 * A model of the Java engine for custom workloads on the static demo, where no JVM is available.
 * It steps virtual workers through virtual time with the same rules and events as the backend.
 * It is not a measurement: thread scheduling is replaced by a small random delay per step.
 */
const FRAME_MILLIS = 25;

type Step = { at: number; order: number; run: () => void };

export function simulate(config: SimulationConfig, random: () => number = Math.random): SimulationFrame[] {
  const { strategy, requests, stock: initialStock, threads, workDelayMillis } = config;
  const runId = `browser-${Date.now()}-${random()}`;
  const frames: SimulationFrame[] = [];
  const steps: Step[] = [];
  const waiting: (() => void)[] = [];

  let now = 0;
  let order = 0;
  let sequence = 0;
  let events: SimulationEvent[] = [];
  let nextRequest = 1;
  let stock = initialStock;
  let lockHeld = false;
  let status: SimulationSnapshot['status'] = 'RUNNING';
  const totals = { completed: 0, successful: 0, rejected: 0, conflicts: 0, activeWorkers: 0 };

  const record = (type: EventType, request: number | null, worker: number | null, value: number | null = null) =>
    events.push({ sequence: ++sequence, type, request, worker, stock: value });
  const after = (delay: number, run: () => void) => steps.push({ at: now + delay, order: order++, run });
  // Sleeping threads wake up a little late; without simulated work a step still takes some time.
  const workTime = () => (workDelayMillis > 0 ? workDelayMillis + 0.2 + random() * 0.6 : 0.005 + random() * 0.02);

  const flush = (elapsedMillis: number) => {
    if (events.length === 0) return;
    frames.push({
      elapsedMillis,
      snapshot: {
        runId,
        status,
        config,
        ...totals,
        oversold: Math.max(0, totals.successful - initialStock),
        remainingStock: stock,
        droppedEvents: 0,
      },
      events,
    });
    events = [];
  };

  const nextTask = (worker: number) => {
    if (nextRequest > requests) return;
    const request = nextRequest++;
    totals.activeWorkers++;
    record('TASK_STARTED', request, worker);
    if (strategy === 'SYNCHRONIZED' || strategy === 'REENTRANT_LOCK') acquire(worker, request);
    else attempt(worker, request);
  };

  const finish = (worker: number, request: number, sold: boolean) => {
    totals[sold ? 'successful' : 'rejected']++;
    totals.completed++;
    totals.activeWorkers--;
    record(sold ? 'RESERVATION_CREATED' : 'RESERVATION_REJECTED', request, worker);
    record('TASK_COMPLETED', request, worker);
    after(0, () => nextTask(worker));
  };

  /** UNSAFE and COMPARE_AND_SET: others may change the stock between the read and the write. */
  const attempt = (worker: number, request: number) => {
    const available = stock;
    record('STOCK_READ', request, worker, available);
    after(workTime(), () => {
      if (available <= 0) return finish(worker, request, false);
      if (strategy === 'COMPARE_AND_SET' && stock !== available) {
        totals.conflicts++;
        record('UPDATE_CONFLICTED', request, worker, available);
        return attempt(worker, request);
      }
      stock = available - 1;
      record('STOCK_UPDATED', request, worker, stock);
      finish(worker, request, true);
    });
  };

  const acquire = (worker: number, request: number) => {
    record('LOCK_WAITING', request, worker);
    const proceed = () => {
      lockHeld = true;
      record('LOCK_ACQUIRED', request, worker);
      const available = stock;
      record('STOCK_READ', request, worker, available);
      after(workTime(), () => {
        const sold = available > 0;
        if (sold) {
          stock = available - 1;
          record('STOCK_UPDATED', request, worker, stock);
        }
        record('LOCK_RELEASED', request, worker);
        lockHeld = false;
        // The fair lock serves the longest waiter; an intrinsic lock promises no order.
        const index = strategy === 'REENTRANT_LOCK' ? 0 : Math.floor(random() * waiting.length);
        waiting.splice(index, 1)[0]?.();
        finish(worker, request, sold);
      });
    };
    if (lockHeld) waiting.push(proceed);
    else proceed();
  };

  record('SIMULATION_STARTED', null, null, initialStock);
  for (let worker = 1; worker <= threads; worker++) after(0, () => nextTask(worker));

  let frameEnd = FRAME_MILLIS;
  while (steps.length > 0) {
    // At most one pending step per worker, so a linear search is enough.
    let first = 0;
    for (let i = 1; i < steps.length; i++) {
      const a = steps[i]!;
      const b = steps[first]!;
      if (a.at < b.at || (a.at === b.at && a.order < b.order)) first = i;
    }
    const step = steps.splice(first, 1)[0]!;
    if (step.at > frameEnd) {
      flush(frameEnd);
      frameEnd = Math.ceil(step.at / FRAME_MILLIS) * FRAME_MILLIS;
    }
    now = step.at;
    step.run();
  }
  status = 'COMPLETED';
  record('SIMULATION_COMPLETED', null, null, stock);
  flush(Math.ceil(now));
  return frames;
}
