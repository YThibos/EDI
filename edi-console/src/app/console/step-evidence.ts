import { Component, computed, input } from '@angular/core';

import { StepCheck } from './sitrep';
import { shipMomentSeenFrom } from './stardate';

const OUTCOME_WORDS: Record<StepCheck['outcome'], string> = {
  passed: 'I ran it and it passed',
  failed: 'I ran it and it failed',
  'not-checked': 'I could not check it',
  'put-back': 'I ran it and it passed',
};

@Component({
  selector: 'app-step-evidence',
  templateUrl: './step-evidence.html',
  styleUrl: './step-evidence.css',
})
export class StepEvidence {
  readonly check = input.required<StepCheck>();
  readonly asksYourWord = input(false);
  readonly zone = input.required<string>();
  readonly generated = input.required<string>();

  protected readonly outcome = computed(() => OUTCOME_WORDS[this.check().outcome]);
  protected readonly checkedAt = computed(() => shipMomentSeenFrom(this.check().at, this.generated(), this.zone()));
}
