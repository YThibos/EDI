import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { ChartedTask, TaskLinks } from './sitrep';
import { LinkChips } from './link-chips';
import { WaitsOnLabel } from './waits-on';

@Component({
  selector: 'app-charted-list',
  imports: [RouterLink, LinkChips, WaitsOnLabel],
  templateUrl: './charted-list.html',
})
export class ChartedList {
  readonly tasks = input.required<ChartedTask[]>();
  readonly links = input<Record<string, TaskLinks>>({});
  readonly total = input.required<number>();
  readonly zone = input('');

  protected readonly projectsOf = projectsOf;
}
