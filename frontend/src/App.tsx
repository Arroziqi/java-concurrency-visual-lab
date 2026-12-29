import { ComparisonPanel } from './components/ComparisonPanel';
import { Controls } from './components/Controls';
import { EventLog } from './components/EventLog';
import { Header } from './components/Header';
import { InventoryPanel } from './components/InventoryPanel';
import { Metrics } from './components/Metrics';
import { WorkersPanel } from './components/WorkersPanel';
import { useLab } from './hooks/useLab';

export default function App() {
  const lab = useLab();
  return (
    <main className="shell">
      <Header connected={lab.connected} isReplay={lab.isReplay} />
      <section className="hero">
        <h1>100 units. 2,100 buyers. <em>How many get sold?</em></h1>
        <p>
          Real Java threads compete for one stock counter. Start without protection and watch it oversell, then try the
          fixes.
        </p>
      </section>
      <Controls
        config={lab.config}
        speed={lab.speed}
        running={lab.running}
        connected={lab.connected}
        isReplay={lab.isReplay}
        onConfig={lab.setConfig}
        onSpeed={lab.setSpeed}
        onRun={lab.run}
        onRunAll={lab.runAll}
      />
      {lab.error && <p className="error" role="alert">{lab.error}</p>}
      <Metrics config={lab.config} snapshot={lab.snapshot} />
      <div className="columns">
        <InventoryPanel config={lab.config} snapshot={lab.snapshot} />
        <WorkersPanel threads={lab.config.threads} workers={lab.workers} />
      </div>
      <div className="columns wide-left">
        <ComparisonPanel results={lab.results} />
        <EventLog log={lab.log} eventCount={lab.eventCount} />
      </div>
    </main>
  );
}
