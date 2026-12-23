import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { OngoingPlan, OngoingTask, TaskLinks, WorkerQuestion } from './sitrep';
import { LinkChips } from './link-chips';
import { PlanRow } from './plan-row';
import { STOPPED_ON_AN_ERROR, stoppedOnAnErrorSince } from './error-stop';
import { shipTime } from './stardate';
import { toneOf } from './tone';
import { WaitsOnLabel } from './waits-on';
import { askedOfMe, questionsByTask } from './worker-questions';

@Component({
  selector: 'app-ongoing-list',
  imports: [RouterLink, LinkChips, PlanRow, WaitsOnLabel],
  templateUrl: './ongoing-list.html',
})
export class OngoingList {
  readonly tasks = input.required<OngoingTask[]>();
  readonly plans = input<OngoingPlan[]>([]);
  readonly links = input<Record<string, TaskLinks>>({});
  readonly workerQuestions = input<WorkerQuestion[]>([]);
  readonly zone = input('');
  readonly generated = input<string | null>(null);

  protected readonly projectsOf = projectsOf;
  protected readonly toneOf = toneOf;
  protected readonly questionOf = computed(() => questionsByTask(this.workerQuestions()));

  protected doing(ongoing: OngoingTask): string {
    if (ongoing.limitResetsAt) {
      return `${ongoing.doing} until ${shipTime(ongoing.limitResetsAt, this.zone())}`;
    }
    if (ongoing.stoppedOnAnErrorAt) {
      const note = ongoing.doing.slice(STOPPED_ON_AN_ERROR.length);
      return `${stoppedOnAnErrorSince(ongoing.stoppedOnAnErrorAt, this.zone())}${note}`;
    }
    return ongoing.doing;
  }

  protected askedOfMe(question: WorkerQuestion): string {
    return askedOfMe(question, this.generated());
  }
}
