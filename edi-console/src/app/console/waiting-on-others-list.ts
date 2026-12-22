import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { OutsideWait, TaskLinks } from './sitrep';
import { LinkChips } from './link-chips';
import { WaitsOnLabel } from './waits-on';

@Component({
  selector: 'app-waiting-on-others-list',
  imports: [RouterLink, LinkChips, WaitsOnLabel],
  templateUrl: './waiting-on-others-list.html',
})
export class WaitingOnOthersList {
  readonly tasks = input.required<OutsideWait[]>();
  readonly links = input<Record<string, TaskLinks>>({});
  readonly zone = input('');

  protected subOf(waiting: OutsideWait): string {
    return [waiting.slice, waiting.why, projectsOf(waiting.projects, waiting.task)].filter((part) => part).join(' · ');
  }
}
