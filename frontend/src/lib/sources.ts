import { decodeRecording, type Recording } from './recording';
import type { SimulationConfig, SimulationFrame } from './types';

/** Where frames come from: a running Java backend, or a recording of one. */
export type FrameSource = {
  kind: 'live' | 'replay';
  connect(onFrame: (frame: SimulationFrame) => void, onConnected: (connected: boolean) => void): () => void;
  start(config: SimulationConfig): Promise<void>;
};

const API = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';

function liveSource(): FrameSource {
  return {
    kind: 'live',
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

function replaySource(): FrameSource {
  let emit: (frame: SimulationFrame) => void = () => {};
  return {
    kind: 'replay',
    connect(onFrame, onConnected) {
      emit = onFrame;
      onConnected(true);
      return () => {
        emit = () => {};
      };
    },
    async start({ strategy }) {
      const response = await fetch(`${import.meta.env.BASE_URL}recordings/${strategy}.json`);
      if (!response.ok) throw new Error('The recording could not be loaded');
      decodeRecording((await response.json()) as Recording).forEach((frame) => emit(frame));
    },
  };
}

export const source = import.meta.env.VITE_REPLAY === 'true' ? replaySource() : liveSource();
