import { Component, computed, input } from '@angular/core';

import { WaitsOn } from './sitrep';
import { stardate } from './stardate';

export const WAITS_ON_YOU: WaitsOn = { party: 'captain', name: null, since: '', stale: false };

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
