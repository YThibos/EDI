import { Component, computed, input } from '@angular/core';

import { shipDay, shipMoment, shipTime } from '../console/stardate';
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
  readonly readAt = input.required<string>();
  readonly zone = input.required<string>();

  protected readonly filled = computed(() => Math.min(100, this.limit()?.usedPercentage ?? 0));
  protected readonly reset = computed(() => {
    const resetsAt = this.limit()?.resetsAt;
    return resetsAt ? `resets at ${this.momentSeenFromTheReading(resetsAt)}` : 'its reset is not named';
  });

  private momentSeenFromTheReading(moment: string): string {
    const sameDay = shipDay(moment, this.zone()) === shipDay(this.readAt(), this.zone());
    return sameDay ? shipTime(moment, this.zone()) : shipMoment(moment, this.zone());
  }
}
