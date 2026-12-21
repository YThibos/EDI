import { Component, computed, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { OngoingPlan, PlanSlice, WorkerQuestion } from './sitrep';
import { toneOf } from './tone';
import { askedOfMe, questionsByTask } from './worker-questions';

const STAGES_IN_PLACE_OF_ONGOING = ['working', 'changing'];

interface SliceQuestion {
  slice: PlanSlice;
  question: WorkerQuestion;
}

@Component({
  selector: 'app-plan-row',
  imports: [RouterLink],
  templateUrl: './plan-row.html',
  styleUrl: './plan-row.css',
})
export class PlanRow {
  readonly plan = input.required<OngoingPlan>();
  readonly workerQuestions = input<WorkerQuestion[]>([]);
  readonly generated = input<string | null>(null);

  protected readonly open = signal(false);
  protected readonly toneOf = toneOf;
  protected readonly counts = computed(() =>
    this.plan()
      .stages.map((stage) => `${stage.count} ${stage.stage}`)
      .join(' · '),
  );
  protected readonly landed = computed(() => this.plan().stages.find((stage) => stage.stage === 'landed')?.count ?? 0);
  protected readonly questions = computed(() => {
    const questionOf = questionsByTask(this.workerQuestions());
    return this.plan().slices.filter(standsInForItsOngoingRow).flatMap((slice): SliceQuestion[] => {
      const question = questionOf.get(slice.task);
      return question ? [{ slice, question }] : [];
    });
  });

  protected askedOfMe(asked: SliceQuestion): string {
    return `Slice ${asked.slice.number}, ${asked.slice.title}, ${askedOfMe(asked.question, this.generated())}`;
  }

  protected toggle(): void {
    this.open.update((open) => !open);
  }
}

function standsInForItsOngoingRow(slice: PlanSlice): boolean {
  return STAGES_IN_PLACE_OF_ONGOING.includes(slice.stage);
}
