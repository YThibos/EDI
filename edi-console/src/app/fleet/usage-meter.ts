import { Component, computed, input } from '@angular/core';

import { shipMomentSeenFrom } from '../console/stardate';
import { UsageLimit } from './fleet';

@Component({
  selector: 'app-usage-meter',
  templateUrl: './usage-meter.html',
  styleUrl: './usage-meter.css',
})
export class UsageMeter {
  readonly name = input.required<string>();
  readonly limit = input.required<UsageLimit | null>();
  readonly outdated = input.required<boolean>();
  readonly generated = input.required<string>();
  readonly zone = input.required<string>();

  protected readonly grey = computed(() => this.outdated() || !!this.limit()?.ended);
  protected readonly filled = computed(() => Math.min(100, this.limit()?.usedPercentage ?? 0));
  protected readonly reset = computed(() => {
    const limit = this.limit();
    return limit?.resetsAt
      ? `${limit.ended ? 'reset' : 'resets'} at ${shipMomentSeenFrom(limit.resetsAt, this.generated(), this.zone())}`
      : 'its reset is not named';
  });
}
