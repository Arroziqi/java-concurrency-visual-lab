// Mirrors backend/src/main/java/dev/arroziqi/lab/simulation. Change both sides together.

export type StrategyType = 'UNSAFE' | 'SYNCHRONIZED' | 'REENTRANT_LOCK' | 'COMPARE_AND_SET';

export type EventType =
  | 'SIMULATION_STARTED'
  | 'TASK_STARTED'
  | 'LOCK_WAITING'
  | 'LOCK_ACQUIRED'
  | 'STOCK_READ'
  | 'STOCK_UPDATED'
  | 'UPDATE_CONFLICTED'
  | 'LOCK_RELEASED'
  | 'RESERVATION_CREATED'
  | 'RESERVATION_REJECTED'
  | 'TASK_COMPLETED'
  | 'SIMULATION_COMPLETED'
  | 'SIMULATION_FAILED'
  | 'SIMULATION_INTERRUPTED';

export type SimulationConfig = {
  strategy: StrategyType;
  requests: number;
  stock: number;
  threads: number;
  workDelayMillis: number;
};

export const sameWorkload = (a: SimulationConfig, b: SimulationConfig): boolean =>
  a.requests === b.requests && a.stock === b.stock && a.threads === b.threads && a.workDelayMillis === b.workDelayMillis;

export type SimulationEvent = {
  sequence: number;
  type: EventType;
  request: number | null;
  worker: number | null;
  stock: number | null;
};

export type SimulationSnapshot = {
  runId: string;
  status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'INTERRUPTED';
  config: SimulationConfig;
  completed: number;
  successful: number;
  rejected: number;
  oversold: number;
  conflicts: number;
  remainingStock: number;
  activeWorkers: number;
  droppedEvents: number;
};

export type SimulationFrame = {
  elapsedMillis: number;
  snapshot: SimulationSnapshot | null;
  events: SimulationEvent[];
};
