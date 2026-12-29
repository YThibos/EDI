export interface Delivery {
  voice: string;
  speed: number;
  melody: number;
  pitch: number;
  effect: number;
  character: string;
  longestSpoken: number;
}

export type NumberSetting = 'speed' | 'melody' | 'pitch' | 'effect' | 'longestSpoken';

export interface SpeechRange {
  lowest: number;
  highest: number;
}

export interface SpeechSettingsShown {
  on: boolean;
  delivery: Delivery;
  settled: Delivery;
  voices: string[];
  characters: string[];
  ranges: Record<NumberSetting, SpeechRange>;
}

export const SLIDERS: readonly { setting: Exclude<NumberSetting, 'longestSpoken'>; name: string; step: number; unit: string }[] = [
  { setting: 'speed', name: 'Speed', step: 0.05, unit: '×' },
  { setting: 'melody', name: 'Melody', step: 0.1, unit: '×' },
  { setting: 'pitch', name: 'Pitch', step: 0.5, unit: ' st' },
  { setting: 'effect', name: 'Effect strength', step: 0.05, unit: '' },
];

const SETTINGS: readonly (keyof Delivery)[] = ['voice', 'speed', 'melody', 'pitch', 'effect', 'character', 'longestSpoken'];

export function sameDelivery(one: Delivery, other: Delivery): boolean {
  return SETTINGS.every((setting) => one[setting] === other[setting]);
}

export function deliveryChange(kept: Delivery, draft: Delivery): string[] {
  return SETTINGS.filter((setting) => kept[setting] !== draft[setting]).flatMap((setting) => [setting, String(draft[setting])]);
}

export function shareOfTheRange(value: number, range: SpeechRange): number {
  return (value - range.lowest) / (range.highest - range.lowest);
}

export function shownValue(value: number, unit: string): string {
  return `${Number(value.toFixed(2))}${unit}`;
}
