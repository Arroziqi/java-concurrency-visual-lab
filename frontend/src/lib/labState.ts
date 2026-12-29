import {
  sameWorkload,
  type SimulationConfig,
  type SimulationEvent,
  type SimulationFrame,
  type SimulationSnapshot,
  type StrategyType,
} from './types';

export type WorkerState = 'idle' | 'running' | 'waiting' | 'locked' | 'retrying';
export type WorkerView = { state: WorkerState; request: number | null };
export type RunResult = { snapshot: SimulationSnapshot; durationMillis: number };

export type LabState = {
  snapshot: SimulationSnapshot | null;
  workers: Record<number, WorkerView>;
  log: SimulationEvent[];
  eventCount: number;
  results: Partial<Record<StrategyType, RunResult>>;
};

export const LOG_LIMIT = 45;
export const emptyState: LabState = { snapshot: null, workers: {}, log: [], eventCount: 0, results: {} };

/** Clears the current run but keeps the comparison of finished runs. */
export const clearRun = (state: LabState): LabState => ({ ...emptyState, results: state.results });

/** Also drops results of another workload: the comparison only makes sense for equal ones. */
export function prepareRun(state: LabState, config: SimulationConfig): LabState {
  const results = Object.fromEntries(
    Object.entries(state.results).filter(([, result]) => sameWorkload(result.snapshot.config, config)),
  );
  return { ...emptyState, results };
}

/**
 * Folds one frame into the view. Totals always come from the server snapshot; events only drive
 * the worker cards and the log. Counting events here as well once showed 2,458 of 2,100 requests.
 */
export function applyFrame(previous: LabState, frame: SimulationFrame): LabState {
  const { snapshot, events } = frame;
  if (!snapshot) return previous;

  const state = previous.snapshot && previous.snapshot.runId !== snapshot.runId ? clearRun(previous) : previous;
  const workers = { ...state.workers };
  for (const event of events) {
    if (event.worker !== null) {
      workers[event.worker] = nextWorker(workers[event.worker], event);
    }
  }
  const finished = snapshot.status === 'COMPLETED' && events.length > 0;
  return {
    snapshot,
    workers,
    log: [...events.slice(-LOG_LIMIT).reverse(), ...state.log].slice(0, LOG_LIMIT),
    eventCount: events.at(-1)?.sequence ?? state.eventCount,
    results: finished
      ? { ...state.results, [snapshot.config.strategy]: { snapshot, durationMillis: frame.elapsedMillis } }
      : state.results,
  };
}

function nextWorker(worker: WorkerView = { state: 'idle', request: null }, event: SimulationEvent): WorkerView {
  switch (event.type) {
    case 'TASK_STARTED':
    case 'LOCK_RELEASED':
      return { state: 'running', request: event.request };
    case 'LOCK_WAITING':
      return { state: 'waiting', request: event.request };
    case 'LOCK_ACQUIRED':
      return { state: 'locked', request: event.request };
    case 'UPDATE_CONFLICTED':
      return { state: 'retrying', request: event.request };
    case 'TASK_COMPLETED':
      return { state: 'idle', request: null };
    default:
      return worker;
  }
}
