import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { OngoingPlan, StandingStill, TaskLinks, WorkerQuestion } from './sitrep';
import { LinkChips } from './link-chips';
import { PlanRow } from './plan-row';
import { STOPPED_ON_AN_ERROR, stoppedOnAnErrorSince } from './error-stop';
import { shipTime } from './stardate';
import { toneOf } from './tone';
import { WaitsOnLabel } from './waits-on';
import { askedOfMe, questionsByTask } from './worker-questions';

@Component({
  selector: 'app-standing-still-list',
  imports: [RouterLink, LinkChips, PlanRow, WaitsOnLabel],
  templateUrl: './standing-still-list.html',
})
export class StandingStillList {
  readonly tasks = input.required<StandingStill[]>();
  readonly plans = input<OngoingPlan[]>([]);
  readonly links = input<Record<string, TaskLinks>>({});
  readonly workerQuestions = input<WorkerQuestion[]>([]);
  readonly generated = input<string | null>(null);
  readonly zone = input('');

  protected readonly projectsOf = projectsOf;
  protected readonly toneOf = toneOf;
  protected readonly questionOf = computed(() => questionsByTask(this.workerQuestions()));

  protected doing(still: StandingStill): string | null {
    if (still.stoppedOnAnErrorAt) {
      const note = (still.doing ?? STOPPED_ON_AN_ERROR).slice(STOPPED_ON_AN_ERROR.length);
      return `${stoppedOnAnErrorSince(still.stoppedOnAnErrorAt, this.zone())}${note}`;
    }
    if (still.limitResetsAt) {
      return `${still.doing} until ${shipTime(still.limitResetsAt, this.zone())}`;
    }
    return still.doing;
  }

  protected askedOfMe(question: WorkerQuestion): string {
    return askedOfMe(question, this.generated());
  }
}
