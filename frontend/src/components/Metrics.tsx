import type { SimulationConfig, SimulationSnapshot } from '../lib/types';

type Props = { config: SimulationConfig; snapshot: SimulationSnapshot | null };

export function Metrics({ config, snapshot }: Props) {
  const oversold = snapshot?.oversold ?? 0;
  const metrics = [
    { title: 'Requests completed', value: snapshot?.completed ?? 0, detail: `of ${config.requests.toLocaleString('en')}`, tone: 'blue' },
    { title: 'Units sold', value: snapshot?.successful ?? 0, detail: `${config.stock} existed`, tone: oversold ? 'red' : 'green' },
    { title: 'Oversold', value: oversold, detail: oversold ? 'customers without a product' : 'must stay 0', tone: oversold ? 'red' : 'green' },
    { title: 'Rejected', value: snapshot?.rejected ?? 0, detail: 'told "sold out"', tone: 'plain' },
    { title: 'Retries', value: snapshot?.conflicts ?? 0, detail: 'compare-and-set conflicts', tone: 'amber' },
  ];
  return (
    <section className="metrics">
      {metrics.map(({ title, value, detail, tone }) => (
        <div key={title} className="metric">
          <span>{title}</span>
          <strong className={tone}>{value.toLocaleString('en')}</strong>
          <small>{detail}</small>
        </div>
      ))}
    </section>
  );
}
