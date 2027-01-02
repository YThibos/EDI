import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';

import { notStoredBecause } from './answer-sentence';
import { ConsoleApi } from './console-api';
import { LinkChips } from './link-chips';
import { AnswerToAnAsk, Ask, TaskLinks } from './sitrep';
import { StepEvidence } from './step-evidence';
import { StepText } from './step-text';
import { waitedWordsOf } from './steps-box-words';

interface Offer {
  answer: AnswerToAnAsk;
  label: string;
}

const OFFERS: Offer[] = [
  { answer: 'do-it', label: 'Do it' },
  { answer: 'myself', label: 'I do it myself' },
  { answer: 'not-now', label: 'Not now' },
];

@Component({
  selector: 'app-ask-entry',
  imports: [LinkChips, StepEvidence, StepText],
  templateUrl: './ask-entry.html',
  styleUrl: './ask-entry.css',
})
export class AskEntry {
  readonly ask = input.required<Ask>();
  readonly links = input<TaskLinks | undefined>(undefined);
  readonly zone = input.required<string>();
  readonly generated = input.required<string>();
  readonly settled = output<void>();

  private readonly api = inject(ConsoleApi);

  protected readonly sending = signal(false);
  protected readonly refusal = signal<string | null>(null);
  protected readonly offers = computed(() => OFFERS.filter((offer) => offer.answer !== this.ask().answer));

  protected readonly waited = computed(() => waitedWordsOf(this.ask().step, this.generated()));

  protected answer(offer: Offer): void {
    this.refusal.set(null);
    this.sending.set(true);
    this.api.answerAsk(this.ask().step.call, offer.answer).subscribe({
      next: () => this.stored(),
      error: (refused: HttpErrorResponse) => this.refused(refused),
    });
  }

  private stored(): void {
    this.sending.set(false);
    this.settled.emit();
  }

  private refused(response: HttpErrorResponse): void {
    this.sending.set(false);
    this.refusal.set(notStoredBecause(response));
  }
}
