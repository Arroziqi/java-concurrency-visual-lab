import { Scale } from 'lucide-react';
import type { LabState } from '../lib/labState';
import { STRATEGIES } from '../lib/strategies';
import { Panel } from './Panel';

export function ComparisonPanel({ results }: Pick<LabState, 'results'>) {
  return (
    <Panel icon={<Scale />} title="Same workload, four strategies" tag="FINISHED RUNS">
      <div className="table-scroll">
        <table>
          <thead>
            <tr><th>Strategy</th><th>Sold</th><th>Oversold</th><th>Retries</th><th>Time</th><th>Verdict</th></tr>
          </thead>
          <tbody>
            {STRATEGIES.map(({ id, name }) => {
              const result = results[id];
              if (!result) {
                return <tr key={id} className="pending"><th>{name}</th><td colSpan={5}>not run yet</td></tr>;
              }
              const { snapshot, durationMillis } = result;
              return (
                <tr key={id}>
                  <th>{name}</th>
                  <td>{snapshot.successful.toLocaleString('en')}</td>
                  <td className={snapshot.oversold ? 'red' : ''}>{snapshot.oversold.toLocaleString('en')}</td>
                  <td>{snapshot.conflicts.toLocaleString('en')}</td>
                  <td>{(durationMillis / 1000).toFixed(1)} s</td>
                  <td><span className={`verdict ${snapshot.oversold ? 'fail' : 'pass'}`}>{snapshot.oversold ? 'Oversold' : 'Correct'}</span></td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <p className="hint">
        Time includes the simulated work and the event stream, so use it to see waiting, not to rank the locks. The
        repository has a separate benchmark without events.
      </p>
    </Panel>
  );
}
