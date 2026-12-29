import { Package } from 'lucide-react';
import type { SimulationConfig, SimulationSnapshot } from '../lib/types';
import { Panel } from './Panel';

type Props = { config: SimulationConfig; snapshot: SimulationSnapshot | null };

export function InventoryPanel({ config, snapshot }: Props) {
  const remaining = snapshot?.remainingStock ?? config.stock;
  const sold = snapshot?.successful ?? 0;
  const missing = sold + remaining - config.stock;
  return (
    <Panel icon={<Package />} title="Shared inventory" tag="ONE COUNTER, MANY THREADS">
      <p className="stock-count"><strong>{remaining}</strong> of {config.stock} left</p>
      <div className={`stock-grid ${config.stock > 200 ? 'dense' : ''}`} aria-hidden="true">
        {Array.from({ length: config.stock }, (_, unit) => (
          <i key={unit} className={unit < remaining ? '' : 'sold'} />
        ))}
      </div>
      <p className={`stock-note ${missing > 0 ? 'bad' : ''}`}>
        {missing > 0
          ? `${sold.toLocaleString('en')} sold, but the counter only fell by ${config.stock - remaining}. ${missing.toLocaleString('en')} updates were lost.`
          : sold > 0
            ? 'Every sale lowered the counter by exactly one.'
            : 'Every sale must lower the counter by exactly one.'}
      </p>
    </Panel>
  );
}
