import { Delivery, SpeechSettingsShown } from './speech';

export const SETTLED: Delivery = { voice: 'bf_emma', speed: 0.9, melody: 1.7, pitch: -2, effect: 1.5, character: 'room', longestSpoken: 600 };

export function speechFixture(changes: Partial<SpeechSettingsShown> = {}): SpeechSettingsShown {
  return {
    on: true,
    delivery: SETTLED,
    settled: SETTLED,
    voices: ['bf_alice', 'bf_emma', 'bf_isabella', 'bf_lily', 'bm_daniel', 'bm_fable', 'bm_george', 'bm_lewis'],
    characters: ['even', 'circuitry', 'room'],
    ranges: {
      speed: { lowest: 0.5, highest: 2 },
      melody: { lowest: 0, highest: 3 },
      pitch: { lowest: -6, highest: 6 },
      effect: { lowest: 0, highest: 2 },
      longestSpoken: { lowest: 100, highest: 10000 },
    },
    ...changes,
  };
}
