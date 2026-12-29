import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { refusalOf } from './answer-sentence';
import { ConsoleApi } from './console-api';
import { projectsOf } from './projects';
import { CheckedStep } from './sitrep';
import { StepEvidence } from './step-evidence';
import { StepText } from './step-text';

@Component({
  selector: 'app-checked-for-you',
  imports: [RouterLink, StepEvidence, StepText],
  templateUrl: './checked-for-you.html',
  styleUrl: './checked-for-you.css',
})
export class CheckedForYou {
  readonly total = input.required<number>();
  readonly zone = input.required<string>();
  readonly generated = input.required<string>();
  readonly settled = output<void>();

  private readonly api = inject(ConsoleApi);

  protected readonly unfolded = signal(false);
  protected readonly steps = signal<CheckedStep[]>([]);
  protected readonly unread = signal<string | null>(null);
  protected readonly puttingBack = signal<string | null>(null);
  protected readonly refusal = signal<string | null>(null);
  protected readonly projectsOf = projectsOf;
  protected readonly howMany = computed(() => (this.total() === 1 ? '1 step' : `${this.total()} steps`));

  constructor() {
    effect((onCleanup) => {
      this.generated();
      if (this.unfolded()) {
        const reading = this.api.checkedForYou().subscribe({
          next: (steps) => this.shown(steps),
          error: (refused: HttpErrorResponse) => this.unread.set(refusalOf(refused)),
        });
        onCleanup(() => reading.unsubscribe());
      }
    });
  }

  protected putBack(call: string): void {
    this.refusal.set(null);
    this.puttingBack.set(call);
    this.api.putBack(call).subscribe({
      next: () => this.isBack(),
      error: (refused: HttpErrorResponse) => this.refused(refused),
    });
  }

  private shown(steps: CheckedStep[]): void {
    this.unread.set(null);
    this.steps.set(steps);
  }

  private isBack(): void {
    this.puttingBack.set(null);
    this.settled.emit();
  }

  private refused(response: HttpErrorResponse): void {
    this.puttingBack.set(null);
    this.refusal.set(refusalOf(response));
  }
}
