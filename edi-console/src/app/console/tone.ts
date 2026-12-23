export type Tone = 'online' | 'warn' | 'danger' | 'info' | 'neutral';

const TONES: Record<string, Tone> = {
  working: 'online',
  done: 'online',
  paused: 'warn',
  waiting: 'warn',
  blocked: 'danger',
  failed: 'danger',
  starting: 'info',
  'with me': 'info',
  'usage limit': 'neutral',
  error: 'danger',
  busy: 'online',
  idle: 'neutral',
  'context full': 'danger',
  'launch failed': 'danger',
  dead: 'danger',
  stopped: 'neutral',
  finished: 'online',
  delivered: 'warn',
  ready: 'warn',
  changing: 'danger',
  'report ready': 'online',
  'not landed': 'danger',
  merged: 'online',
  landed: 'online',
  retired: 'online',
  dropped: 'neutral',
  queued: 'neutral',
};

export function toneOf(state: string): Tone {
  return TONES[state] ?? 'info';
}
