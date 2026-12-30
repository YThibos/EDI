import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';

import { LinkChips } from './link-chips';
import { MergedDelivery, StepAfterLanding, TaskLinks, Ticket } from './sitrep';
import { StepEvidence } from './step-evidence';
import { StepText } from './step-text';
import { StepGroup, kindWordOf, sliceNameOf, stepGroupsOf } from './steps-box-words';

interface NotesOfASlice {
  slice: string | null;
  notes: string[];
}

@Component({
  selector: 'app-steps-box',
  imports: [LinkChips, NgTemplateOutlet, StepEvidence, StepText],
  templateUrl: './steps-box.html',
  styleUrl: './steps-box.css',
})
export class StepsBox {
  readonly delivery = input<MergedDelivery | null>(null);
  readonly ticket = input<Ticket | null>(null);
  readonly links = input<Record<string, TaskLinks>>({});
  readonly zone = input.required<string>();
  readonly generated = input.required<string>();
  readonly ticking = input<string | null>(null);
  readonly tickStep = output<StepAfterLanding>();

  protected readonly kindWordOf = kindWordOf;
  protected readonly groups = computed<StepGroup[]>(() => {
    const ticket = this.ticket();
    return ticket ? stepGroupsOf(ticket) : [{ heading: '', steps: this.delivery()?.steps ?? [] }];
  });
  protected readonly notes = computed<NotesOfASlice[]>(() => {
    const ticket = this.ticket();
    const notes = ticket ? ticket.slices.map((slice) => ({ slice: slice.name, notes: slice.notes })) : [{ slice: null, notes: this.delivery()?.notes ?? [] }];
    return notes.filter((ofASlice) => ofASlice.notes.length > 0);
  });
  protected readonly noteCount = computed(() => this.notes().reduce((count, ofASlice) => count + ofASlice.notes.length, 0));

  protected isTickingOff(step: StepAfterLanding): boolean {
    const ticking = this.ticking();
    return ticking === step.call || ticking === (this.ticket() ?? this.delivery())?.call;
  }

  protected sliceOf(step: StepAfterLanding): string | null {
    const ticket = this.ticket();
    return ticket ? `${sliceNameOf(ticket, step.task)} · step ${step.number}` : null;
  }
}
