import { Component, computed, input } from '@angular/core';

import { segmentsOf } from './ansi';

@Component({
  selector: 'app-pane-lines',
  templateUrl: './pane-lines.html',
  styleUrl: './pane-lines.css',
})
export class PaneLines {
  readonly lines = input.required<string[]>();
  readonly label = input.required<string>();

  protected readonly coloured = computed(() => this.lines().map(segmentsOf));
}
