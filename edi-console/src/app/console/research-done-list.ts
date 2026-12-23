import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { ResearchDone, TaskLinks } from './sitrep';
import { LinkChips } from './link-chips';
import { WaitsOnLabel } from './waits-on';

@Component({
  selector: 'app-research-done-list',
  imports: [RouterLink, LinkChips, WaitsOnLabel],
  templateUrl: './research-done-list.html',
})
export class ResearchDoneList {
  readonly tasks = input.required<ResearchDone[]>();
  readonly links = input<Record<string, TaskLinks>>({});
  readonly zone = input('');

  protected readonly projectsOf = projectsOf;
}
