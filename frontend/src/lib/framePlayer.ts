import type { SimulationFrame } from './types';

/**
 * Shows frames at the pace the JVM produced them, divided by the chosen speed. Live and recorded
 * runs both pass through here, so slow motion works the same for either.
 */
export class FramePlayer {
  private queue: SimulationFrame[] = [];
  private timer: ReturnType<typeof setTimeout> | undefined;
  private lastElapsed = 0;
  private lastShownAt = 0;

  constructor(
    private readonly show: (frame: SimulationFrame) => void,
    public speed = 1,
  ) {}

  enqueue(frame: SimulationFrame): void {
    // The first message after connecting only carries the current totals; it has no place in time.
    if (frame.events.length === 0) {
      if (this.queue.length === 0) this.show(frame);
      return;
    }
    this.queue.push(frame);
    this.schedule();
  }

  setSpeed(speed: number): void {
    this.speed = speed;
    clearTimeout(this.timer);
    this.timer = undefined;
    this.schedule();
  }

  clear(): void {
    clearTimeout(this.timer);
    this.timer = undefined;
    this.queue = [];
    this.lastElapsed = 0;
    this.lastShownAt = 0;
  }

  private schedule(): void {
    const next = this.queue[0];
    if (!next || this.timer !== undefined) return;
    const gap = this.lastShownAt === 0 ? 0 : (next.elapsedMillis - this.lastElapsed) / this.speed;
    const delay = Math.max(0, this.lastShownAt + gap - Date.now());
    this.timer = setTimeout(() => {
      this.timer = undefined;
      this.queue.shift();
      this.lastElapsed = next.elapsedMillis;
      this.lastShownAt = Date.now();
      this.show(next);
      this.schedule();
    }, delay);
  }
}
