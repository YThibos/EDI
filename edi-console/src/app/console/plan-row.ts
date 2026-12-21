import { Component, computed, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { OngoingPlan } from './sitrep';
import { toneOf } from './tone';

@Component({
  selector: 'app-plan-row',
  imports: [RouterLink],
  templateUrl: './plan-row.html',
  styleUrl: './plan-row.css',
})
export class PlanRow {
  readonly plan = input.required<OngoingPlan>();

  protected readonly open = signal(false);
  protected readonly toneOf = toneOf;
  protected readonly counts = computed(() =>
    this.plan()
      .stages.map((stage) => `${stage.count} ${stage.stage}`)
      .join(' · '),
  );
  protected readonly landed = computed(() => this.plan().stages.find((stage) => stage.stage === 'landed')?.count ?? 0);

  protected toggle(): void {
    this.open.update((open) => !open);
  }
}
