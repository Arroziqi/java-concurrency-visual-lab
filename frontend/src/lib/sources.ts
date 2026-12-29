import { simulate } from './browserSimulation';
import { decodeRecording, type Recording } from './recording';
import { sameWorkload, type SimulationConfig, type SimulationFrame } from './types';

/** What produced the numbers on screen. The UI must always say which one it is. */
export type Origin = 'jvm' | 'recording' | 'browser';

/** Where frames come from: a running Java backend, or the static demo without one. */
export type FrameSource = {
  originOf(config: SimulationConfig): Origin;
  connect(onFrame: (frame: SimulationFrame) => void, onConnected: (connected: boolean) => void): () => void;
  start(config: SimulationConfig): Promise<void>;
};

const API = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';

function liveSource(): FrameSource {
  return {
    originOf: () => 'jvm',
    connect(onFrame, onConnected) {
      const stream = new EventSource(`${API}/api/simulations/events`);
      stream.onopen = () => onConnected(true);
      stream.onerror = () => onConnected(false);
      stream.addEventListener('frame', (message) => onFrame(JSON.parse(message.data) as SimulationFrame));
      return () => stream.close();
    },
    async start(config) {
      const response = await fetch(`${API}/api/simulations`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(config),
      });
      if (!response.ok) {
        const problem = (await response.json().catch(() => null)) as { detail?: string } | null;
        throw new Error(problem?.detail ?? `The Java API answered ${response.status}`);
      }
    },
  };
}

/** The workload that scripts/record-demo.mjs recorded. */
const RECORDED: Omit<SimulationConfig, 'strategy'> = { requests: 2100, stock: 100, threads: 20, workDelayMillis: 2 };

/** Replays real JVM runs for the recorded workload and models every other workload in the browser. */
function staticSource(): FrameSource {
  const originOf = (config: SimulationConfig): Origin =>
    sameWorkload(config, { ...RECORDED, strategy: config.strategy }) ? 'recording' : 'browser';
  let emit: (frame: SimulationFrame) => void = () => {};
  return {
    originOf,
    connect(onFrame, onConnected) {
      emit = onFrame;
      onConnected(true);
      return () => {
        emit = () => {};
      };
    },
    async start(config) {
      if (originOf(config) === 'browser') {
        simulate(config).forEach((frame) => emit(frame));
        return;
      }
      const response = await fetch(`${import.meta.env.BASE_URL}recordings/${config.strategy}.json`);
      if (!response.ok) throw new Error('The recording could not be loaded');
      decodeRecording((await response.json()) as Recording).forEach((frame) => emit(frame));
    },
  };
}

export const source = import.meta.env.VITE_REPLAY === 'true' ? staticSource() : liveSource();
