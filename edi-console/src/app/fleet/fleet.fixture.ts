import { Fleet, WorkerInView } from './fleet';

export function workerFixture(changes: Partial<WorkerInView> = {}): WorkerInView {
  return {
    worker: 'fit-lamp#1',
    task: 'fit-lamp',
    key: 'EDI-31',
    title: 'Fit the lamp',
    state: { word: 'busy', relation: 'since', at: '2026-10-15T06:02:00Z', why: null },
    model: 'claude-opus-5-5',
    effort: 'high',
    context: { percentage: 41, high: false },
    lastLines: ['\u001b[31mThe lamp is lit\u001b[0m', 'Trimming the wick'],
    ...changes,
  };
}

export function fleetFixture(changes: Partial<Fleet> = {}): Fleet {
  return {
    generated: '2026-10-15T06:17:35Z',
    zone: 'Europe/Brussels',
    workers: [workerFixture()],
    primary: { live: true, ediWait: 'following', waitingSince: '2026-10-15T05:30:00Z', tasksInFlight: 1, waitMissing: false },
    usage: {
      readAt: '2026-10-15T06:17:00Z',
      outdated: false,
      fiveHour: { usedPercentage: 28, resetsAt: '2026-10-15T09:10:00Z', ended: false },
      weekly: { usedPercentage: 72, resetsAt: '2026-10-19T08:00:00Z', ended: false },
    },
    ...changes,
  };
}
