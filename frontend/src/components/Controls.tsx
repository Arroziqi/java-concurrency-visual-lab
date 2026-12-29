import { Layers, Play, Square } from 'lucide-react';
import type { Origin } from '../lib/sources';
import { STRATEGIES, strategyInfo } from '../lib/strategies';
import type { SimulationConfig } from '../lib/types';

type Props = {
  config: SimulationConfig;
  speed: number;
  running: boolean;
  connected: boolean;
  origin: Origin;
  onConfig: (config: SimulationConfig) => void;
  onSpeed: (speed: number) => void;
  onRun: () => void;
  onRunAll: () => void;
  onStop: () => void;
  onResetWorkload: () => void;
};

const FIELDS = [
  { key: 'requests', label: 'Requests', min: 1, max: 10_000 },
  { key: 'stock', label: 'Stock', min: 1, max: 1_000 },
  { key: 'threads', label: 'Threads', min: 1, max: 64 },
  { key: 'workDelayMillis', label: 'Work, ms', min: 0, max: 100 },
] as const;

const SPEEDS = [
  { value: 1, label: '1×' },
  { value: 0.5, label: '½×' },
  { value: 0.1, label: '⅒×' },
];

export function Controls({ config, speed, running, connected, origin, onConfig, onSpeed, onRun, onRunAll, onStop, onResetWorkload }: Props) {
  const selected = strategyInfo(config.strategy);
  const invalid = FIELDS.find(({ key, min, max }) => config[key] < min || config[key] > max);
  const canRun = !running && connected && !invalid;
  return (
    <section className="controls panel">
      <div className="strategies" role="radiogroup" aria-label="Strategy">
        {STRATEGIES.map((strategy) => (
          <button
            key={strategy.id}
            role="radio"
            aria-checked={strategy.id === config.strategy}
            className={`strategy ${strategy.id === 'UNSAFE' ? 'danger' : ''}`}
            disabled={running}
            onClick={() => onConfig({ ...config, strategy: strategy.id })}
          >
            <b>{strategy.name}</b>
            <small>{strategy.tag}</small>
          </button>
        ))}
      </div>
      <div className="explain">
        <p>{selected.summary}</p>
        <pre><code>{selected.code}</code></pre>
      </div>
      <div className="settings">
        <fieldset disabled={running}>
          {FIELDS.map(({ key, label, min, max }) => (
            <label key={key}>
              {label}
              <input
                type="number"
                min={min}
                max={max}
                value={config[key]}
                onChange={(event) => onConfig({ ...config, [key]: Math.trunc(event.target.valueAsNumber) || 0 })}
              />
            </label>
          ))}
        </fieldset>
        <div className="speeds" role="group" aria-label="Playback speed">
          {SPEEDS.map(({ value, label }) => (
            <button key={value} aria-pressed={speed === value} onClick={() => onSpeed(value)}>{label}</button>
          ))}
        </div>
        <div className="actions">
          {running && origin !== 'jvm' ? (
            <button className="primary" onClick={onStop}><Square size={14} fill="currentColor" />Stop</button>
          ) : (
            <button className="primary" disabled={!canRun} onClick={onRun}>
              <Play size={15} fill="currentColor" />{running ? 'Running' : 'Run'}
            </button>
          )}
          <button className="secondary" disabled={!canRun} onClick={onRunAll}>
            <Layers size={15} />Compare all four
          </button>
        </div>
      </div>
      {invalid && (
        <p className="workload-error" role="alert">
          {invalid.label} must be between {invalid.min.toLocaleString('en')} and {invalid.max.toLocaleString('en')}.
        </p>
      )}
      {origin === 'recording' && (
        <p className="origin-note">
          You are watching a recording of the real Java engine, at its original pace. Change any number to try your own
          workload; this page has no server, so that runs as a simulation in your browser.
        </p>
      )}
      {origin === 'browser' && (
        <p className="origin-note simulated">
          <b>Browser simulation.</b> Your workload follows the same rules as the Java engine, but these are not JVM
          results. Clone the repository to run it on real threads.{' '}
          <button disabled={running} onClick={onResetWorkload}>Back to the recorded run</button>
        </p>
      )}
    </section>
  );
}
