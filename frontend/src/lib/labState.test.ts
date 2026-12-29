import { describe, expect, it } from 'vitest';
import { applyFrame, clearRun, emptyState, LOG_LIMIT, prepareRun } from './labState';
import type { EventType, SimulationEvent, SimulationFrame, SimulationSnapshot } from './types';

const snapshot = (changes: Partial<SimulationSnapshot> = {}): SimulationSnapshot => ({
  runId: 'run-1',
  status: 'RUNNING',
  config: { strategy: 'REENTRANT_LOCK', requests: 2100, stock: 100, threads: 20, workDelayMillis: 2 },
  completed: 0,
  successful: 0,
  rejected: 0,
  oversold: 0,
  conflicts: 0,
  remainingStock: 100,
  activeWorkers: 0,
  droppedEvents: 0,
  ...changes,
});
const event = (sequence: number, type: EventType, worker = 1): SimulationEvent => ({ sequence, type, request: 7, worker, stock: null });
const frame = (events: SimulationEvent[], changes: Partial<SimulationSnapshot> = {}): SimulationFrame => ({
  elapsedMillis: 10,
  snapshot: snapshot(changes),
  events,
});

describe('applyFrame', () => {
  it('takes totals from the snapshot and never adds the events on top', () => {
    const state = applyFrame(emptyState, frame([event(1, 'TASK_COMPLETED'), event(2, 'TASK_COMPLETED')], { completed: 2100 }));
    expect(state.snapshot?.completed).toBe(2100);
  });

  it('follows a worker through the lock', () => {
    const states = (['TASK_STARTED', 'LOCK_WAITING', 'LOCK_ACQUIRED', 'LOCK_RELEASED', 'TASK_COMPLETED'] as const).map(
      (type) => applyFrame(emptyState, frame([event(1, type)])).workers[1]?.state,
    );
    expect(states).toEqual(['running', 'waiting', 'locked', 'running', 'idle']);
  });

  it('keeps the newest events first and caps the log', () => {
    const events = Array.from({ length: 200 }, (_, i) => event(i + 1, 'STOCK_READ'));
    const state = applyFrame(emptyState, frame(events));
    expect(state.log).toHaveLength(LOG_LIMIT);
    expect(state.log[0]?.sequence).toBe(200);
    expect(state.eventCount).toBe(200);
  });

  it('starts clean when another run begins but remembers finished results', () => {
    const done = applyFrame(emptyState, frame([event(9, 'SIMULATION_COMPLETED')], { status: 'COMPLETED' }));
    const next = applyFrame(done, frame([event(1, 'TASK_STARTED', 2)], { runId: 'run-2' }));
    expect(Object.keys(next.workers)).toEqual(['2']);
    expect(next.log).toHaveLength(1);
    expect(next.results.REENTRANT_LOCK?.snapshot.runId).toBe('run-1');
    expect(clearRun(next).results).toBe(next.results);
  });

  it('compares only runs of the same workload', () => {
    const done = applyFrame(emptyState, frame([event(9, 'SIMULATION_COMPLETED')], { status: 'COMPLETED' }));
    const { config } = snapshot();
    expect(prepareRun(done, { ...config, strategy: 'UNSAFE' }).results.REENTRANT_LOCK).toBeDefined();
    expect(prepareRun(done, { ...config, stock: 5 }).results).toEqual({});
  });

  it('ignores the empty greeting before the first run', () => {
    expect(applyFrame(emptyState, { elapsedMillis: 0, snapshot: null, events: [] })).toBe(emptyState);
  });
});
