import { Component, computed, effect, inject, signal } from '@angular/core';
import { catchError, exhaustMap, filter, fromEvent, merge, of, timer } from 'rxjs';

import { AccessNotice } from '../console/access-notice';
import { ConsoleApi } from '../console/console-api';
import { ConsoleHeader } from '../console/console-header';
import { SitrepReading } from '../console/sitrep-reading';
import { Fleet } from './fleet';
import { HealthStrip } from './health-strip';
import { WorkerTile } from './worker-tile';

const READ_EVERY = 5_000;

@Component({
  selector: 'app-fleet-view',
  imports: [AccessNotice, ConsoleHeader, HealthStrip, WorkerTile],
  templateUrl: './fleet-view.html',
  styleUrl: './fleet-view.css',
  providers: [SitrepReading],
})
export class FleetView {
  protected readonly reading = inject(SitrepReading);
  protected readonly fleet = signal<Fleet | null>(null);
  protected readonly unread = signal(false);
  private readonly api = inject(ConsoleApi);
  private readonly signedIn = computed(() => this.reading.access() === 'signed-in');

  constructor() {
    effect((onCleanup) => {
      if (this.signedIn()) {
        onCleanup(this.keepReading());
      }
    });
  }

  private keepReading(): () => void {
    const reads = merge(timer(0, READ_EVERY), fromEvent(document, 'visibilitychange'))
      .pipe(
        filter(() => document.visibilityState !== 'hidden'),
        exhaustMap(() => this.api.fleet().pipe(catchError(() => of(null)))),
      )
      .subscribe((fleet) => this.show(fleet));
    return () => {
      reads.unsubscribe();
      this.forget();
    };
  }

  private show(fleet: Fleet | null): void {
    this.fleet.set(fleet);
    this.unread.set(!fleet);
    if (!fleet) {
      this.reading.refresh();
    }
  }

  private forget(): void {
    this.fleet.set(null);
    this.unread.set(false);
  }
}
