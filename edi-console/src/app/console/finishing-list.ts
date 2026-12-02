import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { FinishingTask, TaskLinks } from './sitrep';
import { LinkChips } from './link-chips';
import { toneOf } from './tone';

@Component({
  selector: 'app-finishing-list',
  imports: [RouterLink, LinkChips],
  templateUrl: './finishing-list.html',
})
export class FinishingList {
  readonly tasks = input.required<FinishingTask[]>();
  readonly links = input<Record<string, TaskLinks>>({});

  protected readonly projectsOf = projectsOf;
  protected readonly toneOf = toneOf;
}
