import type { EventType, SimulationConfig, SimulationFrame, SimulationSnapshot } from './types';

/** Compact form written by scripts/record-demo.mjs from a real run of the Java engine. */
export type Recording = {
  recordedAt: string;
  java: string;
  runId: string;
  config: SimulationConfig;
  eventTypes: EventType[];
  frames: RecordedFrame[];
};

type RecordedFrame = {
  t: number;
  status: SimulationSnapshot['status'];
  /** completed, successful, rejected, oversold, conflicts, remainingStock, activeWorkers */
  totals: [number, number, number, number, number, number, number];
  /** sequence, event type index, request, worker, stock */
  events: [number, number, number | null, number | null, number | null][];
};

export function decodeRecording(recording: Recording): SimulationFrame[] {
  return recording.frames.map((frame) => {
    const [completed, successful, rejected, oversold, conflicts, remainingStock, activeWorkers] = frame.totals;
    return {
      elapsedMillis: frame.t,
      snapshot: {
        runId: recording.runId,
        status: frame.status,
        config: recording.config,
        completed,
        successful,
        rejected,
        oversold,
        conflicts,
        remainingStock,
        activeWorkers,
        droppedEvents: 0,
      },
      events: frame.events.map(([sequence, type, request, worker, stock]) => ({
        sequence,
        type: recording.eventTypes[type]!,
        request,
        worker,
        stock,
      })),
    };
  });
}
