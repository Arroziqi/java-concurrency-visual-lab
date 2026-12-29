import { describe, expect, it } from 'vitest';
import { simulate } from './browserSimulation';
import { STRATEGIES } from './strategies';
import type { SimulationConfig, StrategyType } from './types';

const DEFAULT: SimulationConfig = { strategy: 'UNSAFE', requests: 2100, stock: 100, threads: 20, workDelayMillis: 2 };
const run = (changes: Partial<SimulationConfig>) => {
  const frames = simulate({ ...DEFAULT, ...changes });
  return { frames, events: frames.flatMap((frame) => frame.events), last: frames.at(-1)!.snapshot! };
};
const ALL = STRATEGIES.map((strategy) => strategy.id);
const SAFE = ALL.filter((id) => id !== 'UNSAFE');

describe('browser simulation', () => {
  it.each(ALL)('%s accounts for every request and event', (strategy) => {
    const { events, last } = run({ strategy });
    const count = (type: string) => events.filter((event) => event.type === type).length;
    expect(last).toMatchObject({ status: 'COMPLETED', completed: 2100, activeWorkers: 0 });
    expect(count('RESERVATION_CREATED')).toBe(last.successful);
    expect(count('RESERVATION_REJECTED')).toBe(last.rejected);
    expect(count('UPDATE_CONFLICTED')).toBe(last.conflicts);
    expect(events.every((event, index) => event.sequence === index + 1)).toBe(true);
  });

  it.each(SAFE)('%s never oversells, whatever the workload', (strategy) => {
    for (const [requests, stock, threads, workDelayMillis] of [[1, 1, 1, 0], [50, 100, 64, 1], [500, 7, 3, 0], [3000, 1000, 64, 5]] as const) {
      const { last } = run({ strategy, requests, stock, threads, workDelayMillis });
      expect(last.successful).toBe(Math.min(requests, stock));
      expect(last.remainingStock).toBe(stock - last.successful);
    }
  });

  it('oversells without protection, about as badly as the recorded JVM run', () => {
    expect(run({}).last.oversold).toBeGreaterThan(1500);
    expect(run({ threads: 1 }).last.oversold).toBe(0);
  });

  it.each(['SYNCHRONIZED', 'REENTRANT_LOCK'] as StrategyType[])('%s has one owner at a time', (strategy) => {
    let owner: number | null = null;
    for (const event of run({ strategy }).events) {
      if (event.type === 'LOCK_ACQUIRED') {
        expect(owner).toBeNull();
        owner = event.worker;
      }
      if (event.type === 'LOCK_RELEASED') owner = null;
    }
  });

  it('keeps frames in time order', () => {
    const times = run({ strategy: 'REENTRANT_LOCK' }).frames.map((frame) => frame.elapsedMillis);
    expect(times).toEqual([...times].sort((a, b) => a - b));
  });
});
