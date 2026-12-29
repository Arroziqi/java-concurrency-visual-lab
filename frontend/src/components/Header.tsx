import { Cpu } from 'lucide-react';

type Props = { connected: boolean; isReplay: boolean };

export function Header({ connected, isReplay }: Props) {
  const status = isReplay ? 'REPLAYING RECORDED JVM RUNS' : connected ? 'CONNECTED TO JAVA ENGINE' : 'WAITING FOR JAVA ENGINE';
  return (
    <header className="topbar">
      <div className="brand">
        <span className="brand-mark"><Cpu size={19} /></span>
        <span className="brand-name">JAVA<em>LAB</em></span>
      </div>
      <div className={`connection ${connected ? 'online' : ''}`}><i />{status}</div>
    </header>
  );
}
