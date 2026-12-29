import { Cpu } from 'lucide-react';
import type { Origin } from '../lib/sources';

type Props = { connected: boolean; origin: Origin };

export function Header({ connected, origin }: Props) {
  const status = {
    jvm: connected ? 'CONNECTED TO JAVA ENGINE' : 'WAITING FOR JAVA ENGINE',
    recording: 'RECORDED JVM RUN',
    browser: 'BROWSER SIMULATION, NOT A JVM',
  }[origin];
  return (
    <header className="topbar">
      <div className="brand">
        <span className="brand-mark"><Cpu size={19} /></span>
        <span className="brand-name">JAVA<em>LAB</em></span>
      </div>
      <div className={`connection ${origin} ${connected ? 'online' : ''}`}><i />{status}</div>
    </header>
  );
}
