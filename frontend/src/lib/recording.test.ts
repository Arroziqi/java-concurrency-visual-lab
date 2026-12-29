import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { decodeRecording, type Recording } from './recording';
import { STRATEGIES } from './strategies';

/** The published demo must tell the truth, so the committed recordings are checked too. */
describe.each(STRATEGIES.map((strategy) => strategy.id))('recording of %s', (strategy) => {
  const file = new URL(`../../public/recordings/${strategy}.json`, import.meta.url);
  const recording = JSON.parse(readFileSync(file, 'utf8')) as Recording;
  const frames = decodeRecording(recording);
  const last = frames.at(-1)!.snapshot!;
  const events = frames.flatMap((frame) => frame.events);

  it('is a complete run of the default workload', () => {
    expect(recording.config).toEqual({ strategy, requests: 2100, stock: 100, threads: 20, workDelayMillis: 2 });
    expect(last.status).toBe('COMPLETED');
    expect(last.completed).toBe(2100);
    expect(last.successful + last.rejected).toBe(2100);
    expect(events.map((event) => event.sequence)).toEqual(events.map((_, index) => index + 1));
  });

  it('has totals that match its own events', () => {
    const count = (type: string) => events.filter((event) => event.type === type).length;
    expect(count('RESERVATION_CREATED')).toBe(last.successful);
    expect(count('RESERVATION_REJECTED')).toBe(last.rejected);
    expect(count('UPDATE_CONFLICTED')).toBe(last.conflicts);
  });

  it(strategy === 'UNSAFE' ? 'oversells' : 'sells exactly the stock', () => {
    if (strategy === 'UNSAFE') expect(last.oversold).toBeGreaterThan(0);
    else expect(last.successful).toBe(100);
  });
});
