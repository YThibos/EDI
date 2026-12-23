import { Component, computed, input } from '@angular/core';

import { shipMomentSeenFrom } from '../console/stardate';
import { PrimaryHealth, UsageReading } from './fleet';
import { UsageMeter } from './usage-meter';

@Component({
  selector: 'app-health-strip',
  imports: [UsageMeter],
  templateUrl: './health-strip.html',
  styleUrl: './health-strip.css',
})
export class HealthStrip {
  readonly primary = input.required<PrimaryHealth>();
  readonly usage = input.required<UsageReading | null>();
  readonly generated = input.required<string>();
  readonly zone = input.required<string>();

  protected readonly wait = computed(() => waitSentence(this.primary(), this.generated(), this.zone()));
  protected readonly readAt = computed(() => {
    const usage = this.usage();
    return usage ? `read at ${shipMomentSeenFrom(usage.readAt, this.generated(), this.zone())}${usage.outdated ? ', over ten minutes ago' : ''}` : 'no reading yet';
  });
}

function waitSentence(primary: PrimaryHealth, generated: string, zone: string): string {
  if (primary.ediWait === 'none') {
    return `No edi wait runs ${primary.waitMissing ? `while ${tasksInFlight(primary.tasksInFlight)}` : 'and no task is in flight'}`;
  }
  const since = primary.waitingSince ? ` since ${shipMomentSeenFrom(primary.waitingSince, generated, zone)}` : '';
  return `My edi wait runs${since}${primary.ediWait === 'once' ? ' and ends at the next wake' : ''}`;
}

function tasksInFlight(count: number): string {
  return count === 1 ? '1 task is in flight' : `${count} tasks are in flight`;
}
