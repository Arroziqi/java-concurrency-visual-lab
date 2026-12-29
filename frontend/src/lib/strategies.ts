import type { StrategyType } from './types';

export type StrategyInfo = {
  id: StrategyType;
  name: string;
  tag: string;
  summary: string;
  code: string;
};

export const STRATEGIES: StrategyInfo[] = [
  {
    id: 'UNSAFE',
    name: 'No protection',
    tag: 'BROKEN',
    summary: 'Check, then act. Several threads read the same stock and all of them sell it.',
    code: `int available = stock;      // 20 threads read 100
if (available <= 0) return false;
stock = available - 1;      // 20 threads write 99
return true;                // 20 sold, stock fell by 1`,
  },
  {
    id: 'SYNCHRONIZED',
    name: 'synchronized',
    tag: 'INTRINSIC LOCK',
    summary: 'One thread at a time. The least code; waiting cannot be interrupted or made fair.',
    code: `synchronized (monitor) {
  if (stock <= 0) return false;
  stock = stock - 1;
  return true;
}`,
  },
  {
    id: 'REENTRANT_LOCK',
    name: 'ReentrantLock',
    tag: 'FAIR LOCK',
    summary: 'First come, first served, and waiting is interruptible. Fairness costs throughput.',
    code: `lock.lockInterruptibly();
try {
  if (stock <= 0) return false;
  stock = stock - 1;
  return true;
} finally {
  lock.unlock();
}`,
  },
  {
    id: 'COMPARE_AND_SET',
    name: 'Compare-and-set',
    tag: 'LOCK-FREE',
    summary: 'Nobody waits: write only if the value is unchanged, otherwise read again and retry.',
    code: `while (true) {
  int available = stock.get();
  if (available <= 0) return false;
  if (stock.compareAndSet(available, available - 1))
    return true;            // else: conflict, retry
}`,
  },
];

export const strategyInfo = (id: StrategyType): StrategyInfo =>
  STRATEGIES.find((strategy) => strategy.id === id)!;
