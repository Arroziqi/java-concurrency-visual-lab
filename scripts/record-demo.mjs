// Records one real run per strategy for the static demo.
// Usage: start the backend, then: node scripts/record-demo.mjs [http://localhost:8080]
import { writeFile } from 'node:fs/promises';

const API = process.argv[2] ?? 'http://localhost:8080';
const OUTPUT = new URL('../frontend/public/recordings/', import.meta.url);
const WORKLOAD = { requests: 2100, stock: 100, threads: 20, workDelayMillis: 2 };

for (const strategy of ['UNSAFE', 'SYNCHRONIZED', 'REENTRANT_LOCK', 'COMPARE_AND_SET']) {
  const recording = await record({ strategy, ...WORKLOAD });
  await writeFile(new URL(`${strategy}.json`, OUTPUT), JSON.stringify(recording));
  const [completed, sold, , oversold] = recording.frames.at(-1).totals;
  console.log(`${strategy}: ${completed} completed, ${sold} sold, ${oversold} oversold, ${recording.frames.length} frames`);
}

async function record(config) {
  const stream = await fetch(`${API}/api/simulations/events`);
  const started = await fetch(`${API}/api/simulations`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(config),
  });
  if (!started.ok) throw new Error(`Start failed: ${started.status} ${await started.text()}`);
  const { runId } = await started.json();

  const eventTypes = [];
  const typeIndex = (type) => (eventTypes.includes(type) ? eventTypes.indexOf(type) : eventTypes.push(type) - 1);
  const frames = [];
  for await (const { elapsedMillis, snapshot, events } of readFrames(stream.body)) {
    if (snapshot?.runId !== runId || events.length === 0) continue;
    if (snapshot.droppedEvents > 0) throw new Error('Events were dropped; the recording would be incomplete');
    frames.push({
      t: elapsedMillis,
      status: snapshot.status,
      totals: [snapshot.completed, snapshot.successful, snapshot.rejected, snapshot.oversold, snapshot.conflicts,
        snapshot.remainingStock, snapshot.activeWorkers],
      events: events.map((e) => [e.sequence, typeIndex(e.type), e.request, e.worker, e.stock]),
    });
    if (events.at(-1).type === 'SIMULATION_COMPLETED') break;
  }
  return { recordedAt: new Date().toISOString(), java: 'Java 21', runId, config, eventTypes, frames };
}

async function* readFrames(body) {
  let buffer = '';
  for await (const chunk of body.pipeThrough(new TextDecoderStream())) {
    buffer += chunk;
    let end;
    while ((end = buffer.indexOf('\n\n')) >= 0) {
      const data = buffer.slice(0, end).split('\n').filter((line) => line.startsWith('data:'));
      buffer = buffer.slice(end + 2);
      if (data.length > 0) yield JSON.parse(data.map((line) => line.slice(5)).join('\n'));
    }
  }
}
