import { useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { Activity, ArrowDownToLine, Check, CircleDot, Cpu, LockKeyhole, Package, Play, Radio, RotateCcw, Server, ShieldCheck, Terminal, X } from 'lucide-react';

type SimEvent = { sequence:number; runId:string; type:string; requestId:string|null; threadName:string; message:string; remainingStock:number|null; timestamp:string };
type Snapshot = { runId:string; status:string; totalRequests:number; completedRequests:number; successfulReservations:number; rejectedReservations:number; remainingStock:number; activeWorkers:number; poolSize:number };
type Worker = { name:string; request:string; state:string; type:string };
const API = import.meta.env.VITE_API_URL || 'http://localhost:8080';
const DEFAULT = { requests:2100, stock:100, threads:20, workDelayMillis:2 };

const labels:Record<string,string> = {SIMULATION_STARTED:'Simulation initialized',REQUESTS_SUBMITTED:'Requests dispatched',THREAD_STARTED:'Worker picked up task',LOCK_WAITING:'Waiting for lock',LOCK_ACQUIRED:'Lock acquired',STOCK_READ:'Inventory read',STOCK_UPDATED:'Inventory decremented',RESERVATION_CREATED:'Reservation committed',RESERVATION_REJECTED:'Reservation rejected',LOCK_RELEASED:'Lock released',REQUEST_COMPLETED:'Request completed',SIMULATION_COMPLETED:'Simulation completed',CONNECTED:'Event stream connected'};
const label = (type:string) => labels[type] || type.replaceAll('_',' ').toLowerCase();
const tone = (type:string) => type.includes('REJECT') ? 'red' : type.includes('CREATED') || type.includes('UPDATED') || type.includes('COMPLETED') ? 'green' : type.includes('LOCK') ? 'amber' : 'blue';

export default function App(){
  const [events,setEvents] = useState<SimEvent[]>([]);
  const [snapshot,setSnapshot] = useState<Snapshot|null>(null);
  const [connected,setConnected] = useState(false);
  const [running,setRunning] = useState(false);
  const [error,setError] = useState('');
  const [config] = useState(DEFAULT);
  const [workers,setWorkers] = useState<Record<string,Worker>>({});
  const [lastStock,setLastStock] = useState(100);
  const sourceRef = useRef<EventSource|null>(null);
  const eventCount = useMemo(()=>events.length,[events]);

  useEffect(()=>{
    const source = new EventSource(`${API}/api/simulations/events`); sourceRef.current=source;
    source.onopen=()=>setConnected(true); source.onerror=()=>setConnected(false);
    source.addEventListener('simulation-event',(raw)=>{
      const event=JSON.parse((raw as MessageEvent).data) as SimEvent;
      setEvents(prev=>[event,...prev].slice(0,160));
      if(event.remainingStock!==null) setLastStock(event.remainingStock);
      setSnapshot(prev => {
        const base = prev || {runId:event.runId,status:'RUNNING',totalRequests:config.requests,completedRequests:0,successfulReservations:0,rejectedReservations:0,remainingStock:config.stock,activeWorkers:0,poolSize:config.threads};
        return {
          ...base,
          status: event.type==='SIMULATION_COMPLETED'?'COMPLETED':event.type==='SIMULATION_FAILED'?'FAILED':base.status,
          completedRequests: base.completedRequests + (event.type==='REQUEST_COMPLETED'?1:0),
          successfulReservations: base.successfulReservations + (event.type==='RESERVATION_CREATED'?1:0),
          rejectedReservations: base.rejectedReservations + (event.type==='RESERVATION_REJECTED'?1:0),
          remainingStock: event.remainingStock===null?base.remainingStock:event.remainingStock,
          activeWorkers: Math.max(0,base.activeWorkers + (event.type==='THREAD_STARTED'?1:event.type==='REQUEST_COMPLETED'?-1:0))
        };
      });
      if(event.type==='SIMULATION_STARTED') setRunning(true);
      if(['SIMULATION_COMPLETED','SIMULATION_FAILED','SIMULATION_INTERRUPTED'].includes(event.type)) setRunning(false);
      if(event.threadName?.startsWith('inventory-worker-')) setWorkers(prev=>{
        const old=prev[event.threadName] || {name:event.threadName,request:'—',state:'idle',type:''};
        const state = event.type==='LOCK_WAITING'?'waiting' : event.type==='LOCK_ACQUIRED'?'locked' : event.type==='THREAD_STARTED'?'running' : event.type==='REQUEST_COMPLETED'?'idle' : old.state;
        return {...prev,[event.threadName]:{...old,request:event.type==='REQUEST_COMPLETED'?'—':(event.requestId||old.request),state,type:event.type}};
      });
    });
    return ()=>{source.close();sourceRef.current=null;};
  },[]);

  useEffect(()=>{ if(!running) return; const timer=window.setInterval(async()=>{try{const r=await fetch(`${API}/api/simulations/current`);if(r.ok){const data=await r.json();setSnapshot(data);setLastStock(data.remainingStock);if(data.status!=='RUNNING')setRunning(false);}}catch{}},500);return()=>clearInterval(timer);},[running]);

  const start=async()=>{
    setError('');setEvents([]);setWorkers({});setSnapshot(null);setLastStock(config.stock);setRunning(true);
    try{const response=await fetch(`${API}/api/simulations`,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(config)});if(!response.ok)throw new Error(await response.text());const initial=await response.json() as Snapshot;setSnapshot(prev=>prev?.runId===initial.runId?{...initial,...prev}:initial);}
    catch(e){setRunning(false);setError(e instanceof Error?e.message:'Unable to start simulation. Is the Java API running?');}
  };
  const reset=()=>{setEvents([]);setSnapshot(null);setWorkers({});setLastStock(config.stock);setRunning(false);};
  const completed=snapshot?.completedRequests||0, success=snapshot?.successfulReservations||0, rejected=snapshot?.rejectedReservations||0;
  const progress=Math.min(100,completed/config.requests*100);
  const workerList=Object.values(workers).sort((a,b)=>a.name.localeCompare(b.name));

  return <main className="shell">
    <header className="topbar"><div className="brand"><div className="brand-mark"><Cpu size={19}/></div><div><div className="brand-name">JAVA<span>LAB</span></div><div className="brand-sub">CONCURRENCY VISUALIZATION STUDIO</div></div></div><div className="top-right"><div className={`connection ${connected?'online':''}`}><span className="pulse"/>{connected?'JAVA EVENT STREAM CONNECTED':'CONNECTING TO JAVA ENGINE'}</div><div className="version">JDK 21 <i/> SPRING BOOT</div></div></header>
    <section className="hero"><div><div className="eyebrow"><span/> LIVE SYSTEM EXPERIMENT <span className="eyebrow-line"/></div><h1>Concurrency <em>Visual Lab</em></h1><p className="subtitle">Watch Java threads compete for shared inventory. Every animation is driven by real events emitted from the JVM.</p></div><div className="hero-actions"><button className="run-btn" onClick={running?undefined:start} disabled={running||!connected}><Play size={16} fill="currentColor"/>{running?'SIMULATION RUNNING':'RUN SIMULATION'}</button><button className="icon-btn" onClick={reset} title="Clear visualization"><RotateCcw size={16}/></button></div></section>
    <section className="config-strip"><div className="config-item"><span>EXECUTION STRATEGY</span><strong><LockKeyhole size={14}/> ReentrantLock <small>FAIR</small></strong></div><div className="config-item"><span>CONCURRENT REQUESTS</span><strong>2,100 <small>REQUESTS</small></strong></div><div className="config-item"><span>INITIAL INVENTORY</span><strong>100 <small>UNITS</small></strong></div><div className="config-item"><span>FIXED THREAD POOL</span><strong>20 <small>WORKERS</small></strong></div><div className="config-status"><span className="status-dot"/>{running?'EXECUTING':snapshot?.status||'READY'}</div></section>
    {error&&<div className="error"><X size={15}/>{error}</div>}
    <section className="metrics-grid">
      <Metric icon={<ArrowDownToLine/>} title="Requests completed" value={completed.toLocaleString()} suffix={`/ ${config.requests.toLocaleString()}`} detail={`${progress.toFixed(1)}% processed`} color="blue"/>
      <Metric icon={<Check/>} title="Successful reservations" value={success.toLocaleString()} detail="Inventory secured" color="green"/>
      <Metric icon={<X/>} title="Rejected requests" value={rejected.toLocaleString()} detail="Insufficient inventory" color="red"/>
      <Metric icon={<Activity/>} title="Active workers" value={snapshot?.activeWorkers??workerList.filter(w=>w.state!=='idle').length} suffix="/ 20" detail="Java executor threads" color="amber"/>
    </section>
    <section className="main-grid">
      <div className="panel inventory-panel"><PanelTitle icon={<Package/>} title="Shared inventory" tag="LOCK-PROTECTED RESOURCE"/><div className="inventory-head"><div><div className="big-number">{lastStock.toString().padStart(3,'0')}<span> / 100</span></div><div className="muted">UNITS AVAILABLE</div></div><div className="inventory-legend"><span><i className="available"/> Available</span><span><i className="reserved"/> Reserved</span></div></div><div className="stock-grid">{Array.from({length:100},(_,i)=><motion.div key={i} className={`stock-cell ${i>=lastStock?'used':''}`} animate={{scale:i===99-lastStock? [1,1.28,1]:1}} transition={{duration:.35}} title={i<lastStock?'Available':'Reserved'}/>)}</div><div className="inventory-foot"><span><b className="green-text">{success}</b> reserved</span><span><b>{lastStock}</b> remaining</span><span>Invariant: <b className="green-text">stock ≥ 0</b></span></div></div>
      <div className="panel flow-panel"><PanelTitle icon={<Activity/>} title="Request lifecycle" tag="REAL-TIME EVENT FLOW"/><div className="flow-stage"><div className="flow-node source"><div className="node-icon"><Radio/></div><div><b>HTTP Requests</b><small>2,100 submitted</small></div><span className="node-count">{config.requests}</span></div><div className="flow-arrow"><span/></div><div className="flow-node queue"><div className="node-icon"><Server/></div><div><b>Executor Queue</b><small>FixedThreadPool · 20</small></div><span className="node-count">{Math.max(0,config.requests-completed-(snapshot?.activeWorkers||0))}</span></div><div className="flow-arrow"><span/></div><div className="flow-node lock"><div className="node-icon"><LockKeyhole/></div><div><b>ReentrantLock</b><small>Fair lock · exclusive access</small></div><span className="lock-pill">MUTEX</span></div><div className="flow-arrow"><span/></div><div className="flow-outcomes"><div className="outcome success"><Check size={15}/><b>{success}</b><small>Reserved</small></div><div className="outcome rejected"><X size={15}/><b>{rejected}</b><small>Rejected</small></div></div></div><div className="flow-note"><ShieldCheck size={15}/><span>Critical section is guarded by a fair <b>java.util.concurrent.locks.ReentrantLock</b>.</span></div></div>
    </section>
    <section className="panel workers-panel"><PanelTitle icon={<Cpu/>} title="Thread pool monitor" tag={`${workerList.length} THREADS OBSERVED`} right={<span className="live-label"><i/> LIVE</span>}/><div className="workers-grid">{Array.from({length:20},(_,i)=>{const name=`inventory-worker-${i+1}`,worker=workers[name];return <motion.div layout key={name} className={`worker-card ${worker?.state||'idle'}`}><div className="worker-top"><span className="worker-dot"/><b>WORKER {String(i+1).padStart(2,'0')}</b><span className="worker-state">{worker?.state||'IDLE'}</span></div><div className="worker-task">{worker?.request||'Awaiting task'}</div><div className="worker-track"><motion.div className="worker-track-fill" animate={{width:worker?.state==='idle'?'0%':worker?.state==='waiting'?'42%':worker?.state==='locked'?'100%':'68%'}} transition={{duration:.25}}/></div><div className="worker-thread">{name}</div></motion.div>})}</div></section>
    <section className="bottom-grid"><div className="panel timeline-panel"><PanelTitle icon={<Terminal/>} title="Execution event stream" tag={`${eventCount} EVENTS RECEIVED`} right={<span className="stream-indicator"><i/> SSE</span>}/><div className="event-list">{events.length===0?<div className="empty"><CircleDot size={22}/><b>Waiting for simulation events</b><span>Run the experiment to watch JVM events arrive here.</span></div>:<AnimatePresence initial={false}>{events.slice(0,45).map((event)=><motion.div layout initial={{opacity:0,y:-8}} animate={{opacity:1,y:0}} key={`${event.runId}-${event.sequence}`} className="event-row"><span className={`event-dot ${tone(event.type)}`}/><time>{new Date(event.timestamp).toLocaleTimeString()}</time><span className={`event-type ${tone(event.type)}`}>{label(event.type)}</span><span className="event-detail">{event.requestId?`${event.requestId} · `:''}{event.message}</span><span className="event-seq">#{event.sequence}</span></motion.div>)}</AnimatePresence>}</div></div><div className="panel integrity-panel"><PanelTitle icon={<ShieldCheck/>} title="Consistency checks" tag="INVARIANTS"/><div className="check-row"><div><b>No overselling</b><small>Successful reservations ≤ initial stock</small></div><span className={success<=config.stock?'pass':'fail'}>{success<=config.stock?'PASS':'FAIL'}</span></div><div className="check-row"><div><b>Non-negative stock</b><small>Inventory must never fall below zero</small></div><span className={lastStock>=0?'pass':'fail'}>{lastStock>=0?'PASS':'FAIL'}</span></div><div className="check-row"><div><b>Request accounting</b><small>Completed = success + rejected</small></div><span className={completed===success+rejected?'pass':'pending'}>{completed===success+rejected?'PASS':'PENDING'}</span></div><div className="check-row"><div><b>Final inventory</b><small>Initial stock − successful reservations</small></div><strong>{lastStock}</strong></div><div className="integrity-callout"><LockKeyhole size={17}/><span>Every stock read and write occurs inside the same lock-protected critical section.</span></div></div></section>
    <footer><div>JAVA CONCURRENCY VISUAL LAB <span>·</span> ENGINEERING EXPERIMENT</div><div>EVENTS ORIGINATE FROM JVM <span>·</span> NOT FRONTEND MOCK DATA</div></footer>
  </main>;
}

function Metric({icon,title,value,suffix,detail,color}:{icon:React.ReactNode,title:string,value:string|number,suffix?:string,detail:string,color:string}){return <div className="metric"><div className={`metric-icon ${color}`}>{icon}</div><div className="metric-copy"><span>{title}</span><div><strong>{value}</strong>{suffix&&<small>{suffix}</small>}</div><em>{detail}</em></div></div>}
function PanelTitle({icon,title,tag,right}:{icon:React.ReactNode,title:string,tag:string,right?:React.ReactNode}){return <div className="panel-title"><div className="panel-title-left"><span className="panel-icon">{icon}</span><b>{title}</b><small>{tag}</small></div>{right}</div>}
