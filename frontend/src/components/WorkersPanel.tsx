import { Cpu } from 'lucide-react';
import type { WorkerState, WorkerView } from '../lib/labState';
import { Panel } from './Panel';

const LABELS: Record<WorkerState, string> = {
  idle: 'idle',
  running: 'working',
  waiting: 'waiting for lock',
  locked: 'holds the lock',
  retrying: 'lost race, retrying',
};

type Props = { threads: number; workers: Record<number, WorkerView> };

export function WorkersPanel({ threads, workers }: Props) {
  return (
    <Panel icon={<Cpu />} title="Worker threads" tag="FIXED THREAD POOL">
      <div className="workers">
        {Array.from({ length: threads }, (_, index) => {
          const worker = workers[index + 1] ?? { state: 'idle' as const, request: null };
          return (
            <div key={index} className={`worker ${worker.state}`}>
              <b>{String(index + 1).padStart(2, '0')}</b>
              <span>{worker.request ? `#${worker.request}` : '—'}</span>
              <small>{LABELS[worker.state]}</small>
            </div>
          );
        })}
      </div>
    </Panel>
  );
}
