import { Component, computed, inject, input, signal } from '@angular/core';

import { BridgeMedia } from './bridge';
import { ReducedMotion } from './reduced-motion';

@Component({
  selector: 'app-bridge-scene',
  templateUrl: './bridge-scene.html',
  styleUrl: './bridge-scene.css',
  providers: [ReducedMotion],
})
export class BridgeScene {
  readonly media = input.required<BridgeMedia>();

  protected readonly arrivalOver = signal(false);
  protected readonly loopPlaysOrFailed = signal(false);
  protected readonly loop = computed(() => (this.moves() && (this.arrivalOver() || !this.media().arrival) ? this.media().loop : null));
  protected readonly arrival = computed(() => (this.moves() && !this.arrivalGaveWay() ? this.media().arrival : null));
  private readonly reducedMotion = inject(ReducedMotion);
  private readonly moves = computed(() => !this.reducedMotion.isPreferred());
  private readonly arrivalGaveWay = computed(() => this.arrivalOver() && (this.loopPlaysOrFailed() || !this.media().loop));
}
