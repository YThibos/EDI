export type Visor = 'idle' | 'question' | 'working';

export interface BridgeMedia {
  still: string | null;
  loop: string | null;
  arrival: string | null;
}

export interface Bridge extends BridgeMedia {
  visor: Visor;
}

const STATE_IN_WORDS: Record<Visor, string> = {
  idle: 'All is quiet',
  question: 'Something waits on you',
  working: 'Work is under way',
};

export function stateInWords(visor: Visor): string {
  return STATE_IN_WORDS[visor];
}
