import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { projectsOf } from './projects';
import { FinishingTask, TaskLinks, WorkerQuestion } from './sitrep';
import { LinkChips } from './link-chips';
import { stoppedOnAnErrorSince } from './error-stop';
import { toneOf } from './tone';
import { askedOfMe, questionsByTask } from './worker-questions';

@Component({
  selector: 'app-finishing-list',
  imports: [RouterLink, LinkChips],
  templateUrl: './finishing-list.html',
})
export class FinishingList {
  readonly tasks = input.required<FinishingTask[]>();
  readonly links = input<Record<string, TaskLinks>>({});
  readonly workerQuestions = input<WorkerQuestion[]>([]);
  readonly generated = input<string | null>(null);
  readonly zone = input('');

  protected readonly projectsOf = projectsOf;
  protected readonly toneOf = toneOf;
  protected readonly questionOf = computed(() => questionsByTask(this.workerQuestions()));

  protected askedOfMe(question: WorkerQuestion): string {
    return askedOfMe(question, this.generated());
  }

  protected stoppedSince(stoppedAt: string): string {
    return stoppedOnAnErrorSince(stoppedAt, this.zone());
  }
}
