import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { fromEvent } from 'rxjs';

const REDUCED_MOTION = '(prefers-reduced-motion: reduce)';

@Injectable()
export class ReducedMotion {
  private readonly query = window.matchMedia(REDUCED_MOTION);
  private readonly preferred = signal(this.query.matches);

  readonly isPreferred = this.preferred.asReadonly();

  constructor() {
    const changes = fromEvent(this.query, 'change').subscribe(() => this.preferred.set(this.query.matches));
    inject(DestroyRef).onDestroy(() => changes.unsubscribe());
  }
}
