import { DestroyRef, Injectable, inject } from '@angular/core';
import { fromEvent } from 'rxjs';

import { ConsoleApi } from './console-api';

@Injectable()
export class PageLook {
  private readonly api = inject(ConsoleApi);

  constructor() {
    this.report();
    const focus = fromEvent(window, 'focus').subscribe(() => this.report());
    const shown = fromEvent(document, 'visibilitychange').subscribe(() => this.report());
    inject(DestroyRef).onDestroy(() => {
      focus.unsubscribe();
      shown.unsubscribe();
    });
  }

  private report(): void {
    if (document.visibilityState === 'visible') {
      this.api.lookedAtThePage().subscribe({ error: () => undefined });
    }
  }
}
