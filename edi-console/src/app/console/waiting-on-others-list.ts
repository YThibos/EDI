import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { OutsideWait, TaskLinks } from './sitrep';
import { LinkChips } from './link-chips';
import { WaitsOnLabel, waitsOnFor } from './waits-on';

@Component({
  selector: 'app-waiting-on-others-list',
  imports: [RouterLink, LinkChips, WaitsOnLabel],
  templateUrl: './waiting-on-others-list.html',
})
export class WaitingOnOthersList {
  readonly tasks = input.required<OutsideWait[]>();
  readonly links = input<Record<string, TaskLinks>>({});
  readonly zone = input('');
  readonly generated = input<string | null>(null);

  protected subOf(waiting: OutsideWait): string {
    return [waiting.slice, this.waitedFor(waiting), projectsOf(waiting.projects, waiting.task)].filter((part) => part).join(' · ');
  }

  private waitedFor(waiting: OutsideWait): string {
    return `${waitsOnFor(waiting.waitsOn, this.generated())}: ${waiting.why}`;
  }
}
