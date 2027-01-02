import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { interval } from 'rxjs';

import { AccessNotice } from '../console/access-notice';
import { ConsoleApi } from '../console/console-api';
import { SitrepReading } from '../console/sitrep-reading';
import { Bridge, BridgeMedia, Visor, stateInWords } from './bridge';
import { BridgeScene } from './bridge-scene';

const ASK_AGAIN_EVERY = 3_000;

@Component({
  selector: 'app-bridge-view',
  imports: [AccessNotice, BridgeScene],
  templateUrl: './bridge-view.html',
  styleUrl: './bridge-view.css',
  providers: [SitrepReading],
})
export class BridgeView {
  protected readonly reading = inject(SitrepReading);
  protected readonly visor = signal<Visor | null>(null);
  protected readonly unread = signal(false);
  protected readonly mediaAtOpening = signal<BridgeMedia | null>(null);
  protected readonly state = computed(() => {
    const visor = this.visor();
    return visor && stateInWords(visor);
  });
  private readonly api = inject(ConsoleApi);
  private readonly cutOff = computed(() => this.reading.access() === 'signed-in' && !this.reading.live());

  constructor() {
    effect(() => {
      if (this.reading.sitrep()) {
        untracked(() => this.read());
      }
    });
    effect((onCleanup) => {
      if (this.cutOff()) {
        onCleanup(this.keepAsking());
      }
    });
  }

  private keepAsking(): () => void {
    const asking = interval(ASK_AGAIN_EVERY).subscribe(() => this.reading.refresh());
    return () => asking.unsubscribe();
  }

  private read(): void {
    this.api.bridge().subscribe({ next: (bridge) => this.show(bridge), error: () => this.showNothingOld() });
  }

  private show(bridge: Bridge): void {
    this.visor.set(bridge.visor);
    this.unread.set(false);
    this.mediaAtOpening.update((opened) => opened ?? bridge);
  }

  private showNothingOld(): void {
    this.visor.set(null);
    this.unread.set(true);
  }
}
