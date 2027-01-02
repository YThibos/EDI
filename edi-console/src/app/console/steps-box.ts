import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';

import { LinkChips } from './link-chips';
import { MergedDelivery, Proof, StepAfterLanding, TaskLinks, Ticket } from './sitrep';
import { StepEvidence } from './step-evidence';
import { StepText } from './step-text';
import { StepGroup, holdsAStop, kindWordOf, sliceNameOf, stepGroupsOf } from './steps-box-words';
import { waitedHoursSince } from './waited';

interface NotesOfASlice {
  slice: string | null;
  notes: string[];
}

interface ProofOfASlice {
  slice: string | null;
  proof: Proof;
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

  protected readonly proven = computed<ProofOfASlice[]>(() => {
    const ticket = this.ticket();
    const delivery = this.delivery();
    if (ticket) {
      return holdsAStop(ticket) ? ticket.slices.flatMap((slice) => slice.proven.map((proof) => ({ slice: slice.name, proof }))) : [];
    }
    return delivery && holdsAStop(delivery) ? delivery.proven.map((proof) => ({ slice: null, proof })) : [];
  });

  protected isTickingOff(step: StepAfterLanding): boolean {
    const ticking = this.ticking();
    return ticking === step.call || ticking === (this.ticket() ?? this.delivery())?.call;
  }

  protected whereItStands(step: StepAfterLanding): string {
    return [this.sliceOf(step), this.waitedFor(step)].filter((part) => part !== null).join(' · ');
  }

  private sliceOf(step: StepAfterLanding): string | null {
    const ticket = this.ticket();
    return ticket ? `${sliceNameOf(ticket, step.task)} · step ${step.number}` : null;
  }

  private waitedFor(step: StepAfterLanding): string | null {
    return step.waitsSince === null ? null : `waiting for ${waitedHoursSince(step.waitsSince, this.generated())}`;
  }
}
