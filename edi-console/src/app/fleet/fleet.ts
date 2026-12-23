export interface Fleet {
  generated: string;
  zone: string;
  workers: WorkerInView[];
  primary: PrimaryHealth;
  usage: UsageReading | null;
}

export interface WorkerInView {
  worker: string;
  task: string;
  key: string | null;
  title: string;
  state: WorkerState;
  model: string;
  effort: string | null;
  context: ContextUse | null;
  lastLines: string[];
}

export interface WorkerState {
  word: string;
  relation: 'since' | 'until' | 'at' | null;
  at: string | null;
  why: string | null;
}

export interface ContextUse {
  percentage: number;
  high: boolean;
}

export interface PrimaryHealth {
  live: boolean;
  ediWait: 'following' | 'once' | 'none';
  waitingSince: string | null;
  tasksInFlight: number;
  waitMissing: boolean;
}

export interface UsageReading {
  readAt: string;
  outdated: boolean;
  fiveHour: UsageLimit | null;
  weekly: UsageLimit | null;
}

export interface UsageLimit {
  usedPercentage: number;
  resetsAt: string | null;
  ended: boolean;
}
