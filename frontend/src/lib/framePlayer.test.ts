import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { FramePlayer } from './framePlayer';
import type { SimulationFrame } from './types';

const frame = (elapsedMillis: number): SimulationFrame => ({
  elapsedMillis,
  snapshot: null,
  events: [{ sequence: elapsedMillis, type: 'STOCK_READ', request: 1, worker: 1, stock: 1 }],
});
let shown: number[];
let player: FramePlayer;

beforeEach(() => {
  vi.useFakeTimers();
  shown = [];
  player = new FramePlayer((next) => shown.push(next.elapsedMillis));
});
afterEach(() => vi.useRealTimers());

it('keeps the original pace', () => {
  [0, 100, 200].forEach((t) => player.enqueue(frame(t)));
  vi.advanceTimersByTime(150);
  expect(shown).toEqual([0, 100]);
  vi.advanceTimersByTime(50);
  expect(shown).toEqual([0, 100, 200]);
});

it('stretches time in slow motion, also when changed halfway', () => {
  [0, 100, 200].forEach((t) => player.enqueue(frame(t)));
  vi.advanceTimersByTime(0);
  player.setSpeed(0.1);
  vi.advanceTimersByTime(999);
  expect(shown).toEqual([0]);
  vi.advanceTimersByTime(1);
  expect(shown).toEqual([0, 100]);
});

it('drops queued frames when cleared', () => {
  [0, 100].forEach((t) => player.enqueue(frame(t)));
  player.clear();
  vi.runAllTimers();
  expect(shown).toEqual([]);
});
