import { Layers, Play } from 'lucide-react';
import { STRATEGIES, strategyInfo } from '../lib/strategies';
import type { SimulationConfig } from '../lib/types';

type Props = {
  config: SimulationConfig;
  speed: number;
  running: boolean;
  connected: boolean;
  isReplay: boolean;
  onConfig: (config: SimulationConfig) => void;
  onSpeed: (speed: number) => void;
  onRun: () => void;
  onRunAll: () => void;
};

const FIELDS = [
  { key: 'requests', label: 'Requests', min: 1, max: 10_000 },
  { key: 'stock', label: 'Stock', min: 1, max: 200 },
  { key: 'threads', label: 'Threads', min: 1, max: 64 },
  { key: 'workDelayMillis', label: 'Work, ms', min: 0, max: 100 },
] as const;

const SPEEDS = [
  { value: 1, label: '1×' },
  { value: 0.5, label: '½×' },
  { value: 0.1, label: '⅒×' },
];

export function Controls({ config, speed, running, connected, isReplay, onConfig, onSpeed, onRun, onRunAll }: Props) {
  const selected = strategyInfo(config.strategy);
  const valid = FIELDS.every(({ key, min, max }) => config[key] >= min && config[key] <= max);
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
        <fieldset disabled={running || isReplay}>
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
          <button className="primary" disabled={running || !connected || !valid} onClick={onRun}>
            <Play size={15} fill="currentColor" />{running ? 'Running' : 'Run'}
          </button>
          <button className="secondary" disabled={running || !connected || !valid} onClick={onRunAll}>
            <Layers size={15} />Compare all four
          </button>
        </div>
      </div>
      {isReplay && (
        <p className="replay-note">
          This page has no server. It replays events recorded from the real Java engine, at the original pace, so the
          numbers above are fixed. Clone the repository to change them.
        </p>
      )}
    </section>
  );
}
