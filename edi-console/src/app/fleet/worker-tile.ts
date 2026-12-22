import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { shipTime } from '../console/stardate';
import { toneOf } from '../console/tone';
import { PaneLines } from '../task/pane-lines';
import { WorkerInView } from './fleet';

@Component({
  selector: 'app-worker-tile',
  imports: [PaneLines, RouterLink],
  templateUrl: './worker-tile.html',
  styleUrl: './worker-tile.css',
})
export class WorkerTile {
  readonly worker = input.required<WorkerInView>();
  readonly zone = input.required<string>();

  protected readonly tone = computed(() => toneOf(this.worker().state.word));
  protected readonly standing = computed(() => {
    const { relation, at, why } = this.worker().state;
    return [relation && at ? `${relation} ${shipTime(at, this.zone())}` : null, why].filter(Boolean).join(', ');
  });
}
