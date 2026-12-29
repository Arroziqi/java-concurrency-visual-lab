import { useCallback, useEffect, useRef, useState } from 'react';
import { FramePlayer } from '../lib/framePlayer';
import { applyFrame, emptyState, prepareRun } from '../lib/labState';
import { source } from '../lib/sources';
import { STRATEGIES } from '../lib/strategies';
import type { SimulationConfig, StrategyType } from '../lib/types';

export const DEFAULT_CONFIG: SimulationConfig = {
  strategy: 'UNSAFE',
  requests: 2100,
  stock: 100,
  threads: 20,
  workDelayMillis: 2,
};
const PAUSE_BETWEEN_RUNS_MILLIS = 900;

export function useLab() {
  const [state, setState] = useState(emptyState);
  const [config, setConfig] = useState(DEFAULT_CONFIG);
  const [connected, setConnected] = useState(false);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState('');
  const [speed, setSpeedState] = useState(1);
  const [pending, setPending] = useState<StrategyType[]>([]);

  const player = useRef<FramePlayer>(null!);
  player.current ??= new FramePlayer((frame) => {
    setState((previous) => applyFrame(previous, frame));
    if (frame.snapshot) setRunning(frame.snapshot.status === 'RUNNING');
  });

  useEffect(() => {
    const disconnect = source.connect((frame) => player.current.enqueue(frame), setConnected);
    return () => {
      disconnect();
      player.current.clear();
    };
  }, []);

  const start = useCallback(async (next: SimulationConfig) => {
    setError('');
    setConfig(next);
    setRunning(true);
    player.current.clear();
    setState((previous) => prepareRun(previous, next));
    try {
      await source.start(next);
    } catch (cause) {
      setRunning(false);
      setPending([]);
      setError(cause instanceof TypeError ? 'The Java API is not reachable. Is the backend running?' : (cause as Error).message);
    }
  }, []);

  // "Compare all": start the next strategy a moment after the previous run finished.
  useEffect(() => {
    const [next, ...rest] = pending;
    if (running || !next) return;
    const timer = setTimeout(() => {
      setPending(rest);
      void start({ ...config, strategy: next });
    }, PAUSE_BETWEEN_RUNS_MILLIS);
    return () => clearTimeout(timer);
  }, [running, pending, config, start]);

  return {
    ...state,
    config,
    connected,
    running: running || pending.length > 0,
    error,
    speed,
    origin: source.originOf(config),
    setConfig,
    setSpeed: (value: number) => {
      setSpeedState(value);
      player.current.setSpeed(value);
    },
    /** Stops the playback. A live run keeps going in the JVM, so there it is not offered. */
    stop: () => {
      player.current.clear();
      setPending([]);
      setRunning(false);
    },
    run: () => void start(config),
    runAll: () => {
      const [first, ...rest] = STRATEGIES.map((strategy) => strategy.id);
      setState(emptyState);
      setPending(rest);
      void start({ ...config, strategy: first! });
    },
  };
}
