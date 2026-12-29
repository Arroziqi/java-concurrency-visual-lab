import { Terminal } from 'lucide-react';
import type { SimulationEvent } from '../lib/types';
import { Panel } from './Panel';

const TONES: Partial<Record<SimulationEvent['type'], string>> = {
  LOCK_WAITING: 'amber',
  LOCK_ACQUIRED: 'amber',
  LOCK_RELEASED: 'amber',
  UPDATE_CONFLICTED: 'red',
  RESERVATION_REJECTED: 'red',
  RESERVATION_CREATED: 'green',
  STOCK_UPDATED: 'green',
};

type Props = { log: SimulationEvent[]; eventCount: number };

export function EventLog({ log, eventCount }: Props) {
  return (
    <Panel icon={<Terminal />} title="Event stream" tag={`${eventCount.toLocaleString('en')} EVENTS FROM THE JVM`}>
      {log.length === 0 ? (
        <p className="empty">Run a strategy to see every read, write and lock.</p>
      ) : (
        <ol className="log">
          {log.map((event) => (
            <li key={event.sequence}>
              <span>{event.sequence}</span>
              <b className={TONES[event.type] ?? 'blue'}>{event.type.toLowerCase().replaceAll('_', ' ')}</b>
              <span>{event.worker ? `w${event.worker} #${event.request}` : ''}</span>
              <span>{event.stock === null ? '' : `stock ${event.stock}`}</span>
            </li>
          ))}
        </ol>
      )}
    </Panel>
  );
}
