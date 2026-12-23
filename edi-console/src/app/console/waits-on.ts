import { Component, computed, input } from '@angular/core';

import { WaitsOn } from './sitrep';
import { stardate } from './stardate';
import { waitedHoursSince } from './waited';

export const WAITS_ON_YOU: WaitsOn = { party: 'captain', name: null, since: '', stale: false };
export const WAITS_ON_A_WORKER: WaitsOn = { party: 'worker', name: null, since: '', stale: false };

export function whoItWaitsOn(waitsOn: WaitsOn): string {
  switch (waitsOn.party) {
    case 'captain':
      return 'you';
    case 'worker':
      return 'a worker';
    case 'outside':
      return waitsOn.name ?? 'someone outside';
    case 'nobody':
      return 'nobody';
  }
}

export function waitsOnFor(waitsOn: WaitsOn, now: string | null): string {
  return `waits on ${whoItWaitsOn(waitsOn)} for ${waitedHoursSince(waitsOn.since, now)}`;
}

@Component({
  selector: 'app-waits-on',
  templateUrl: './waits-on.html',
  styleUrl: './waits-on.css',
})
export class WaitsOnLabel {
  readonly waitsOn = input.required<WaitsOn>();
  readonly zone = input('');

  protected readonly who = computed(() => whoItWaitsOn(this.waitsOn()));
  protected readonly told = computed(() => {
    const since = this.waitsOn().since;
    const waiting = `Waits on ${this.who()}`;
    return since && this.zone() ? `${waiting} since ${stardate(since, this.zone())}` : waiting;
  });
}
