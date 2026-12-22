import { Levels, PersonalityShown } from './personality';

export const BALANCED: Levels = { humour: 3, formality: 3, verbosity: 3, warmth: 3, directness: 3, initiative: 3, depth: 3, enthusiasm: 3, flavour: 3 };
export const PLAIN: Levels = { humour: 1, formality: 3, verbosity: 2, warmth: 2, directness: 4, initiative: 2, depth: 3, enthusiasm: 1, flavour: 1 };
export const DEMO: Levels = { humour: 3, formality: 4, verbosity: 3, warmth: 3, directness: 3, initiative: 3, depth: 3, enthusiasm: 3, flavour: 4 };

export function personalityFixture(changes: Partial<PersonalityShown> = {}): PersonalityShown {
  return {
    address: 'Commander',
    chosen: true,
    levels: BALANCED,
    presets: [
      { name: 'Balanced', levels: BALANCED },
      { name: 'Plain', levels: PLAIN },
      { name: 'Demo', levels: DEMO },
    ],
    ...changes,
  };
}
