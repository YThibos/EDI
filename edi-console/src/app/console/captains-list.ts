import { HttpErrorResponse } from '@angular/common/http';
import { NgTemplateOutlet } from '@angular/common';
import { Component, inject, input, linkedSignal, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { refusalOf } from './answer-sentence';
import { ListEntry, callOf, canBeTicked, isQuiet, opensFurther, stopsAWorker } from './captains-list-entries';
import { ConsoleApi } from './console-api';
import { DecisionCardView } from './decision-card';
import { stoppedOnAnErrorSince } from './error-stop';
import { LinkChips } from './link-chips';
import { projectsOf } from './projects';
import { AnsweredDecision, SettledBoard, StepAfterLanding, TaskLinks, WaitingBoard } from './sitrep';
import { shipTime } from './stardate';
import { waitedSince } from './waited';
import { WAITS_ON_A_WORKER, WAITS_ON_YOU, WaitsOnLabel } from './waits-on';
import { StepsBox } from './steps-box';
import { doneOf, kindsOf, sliceNamesOf, stepsTicked, stillToBeMergedIn } from './steps-box-words';
import { BoxOfSteps, openStepsOf } from './waiting';

@Component({
  selector: 'app-captains-list',
  imports: [RouterLink, LinkChips, DecisionCardView, StepsBox, NgTemplateOutlet, WaitsOnLabel],
  templateUrl: './captains-list.html',
  styleUrl: './captains-list.css',
})
export class CaptainsList {
  readonly entries = input.required<ListEntry[]>();
  readonly zone = input.required<string>();
  readonly generated = input.required<string>();
  readonly links = input<Record<string, TaskLinks>>({});
  readonly settled = output<void>();

  private readonly api = inject(ConsoleApi);

  protected readonly expanded = linkedSignal<ListEntry[], string | null>({
    source: this.entries,
    computation: (entries, previous) => (previous ? stillOpenIn(entries, previous.value) : firstStopperIn(entries)),
  });
  protected readonly ticking = signal<string | null>(null);
  protected readonly refusal = signal<string | null>(null);
  protected readonly waitsOnYou = WAITS_ON_YOU;
  protected readonly waitsOnAWorker = WAITS_ON_A_WORKER;
  protected readonly opensFurther = opensFurther;
  protected readonly canBeTicked = canBeTicked;
  protected readonly isQuiet = isQuiet;
  protected readonly projectsOf = projectsOf;
  protected readonly kindsOf = kindsOf;
  protected readonly doneOf = doneOf;
  protected readonly sliceNamesOf = sliceNamesOf;
  protected readonly stillToBeMergedIn = stillToBeMergedIn;
  protected readonly stepsTicked = stepsTicked;

  protected toggle(entry: ListEntry): void {
    this.expanded.set(this.expanded() === entry.key ? null : entry.key);
  }

  protected tick(entry: ListEntry): void {
    this.tickOff(callOf(entry));
  }

  protected tickStep(step: StepAfterLanding): void {
    this.tickOff(step.call);
  }

  protected isPartlyDone(entry: ListEntry): boolean {
    const box = boxOf(entry);
    return !!box && this.ticking() !== entry.key && openStepsOf(box).length < box.steps.length;
  }

  protected isFirstQuiet(index: number): boolean {
    const entries = this.entries();
    return isQuiet(entries[index]) && (index === 0 || !isQuiet(entries[index - 1]));
  }

  protected tickLabel(entry: ListEntry): string {
    if (isQuiet(entry)) {
      return `${entry.key} waits on slices still to merge; nothing of it is yours now`;
    }
    return canBeTicked(entry) ? `Tick ${entry.key} off the list` : `${entry.key} waits on you; it ticks off once dealt with`;
  }

  protected stopsAWorker(entry: ListEntry): boolean {
    return stopsAWorker(entry);
  }

  protected waited(since: string): string {
    return waitedSince(since, this.generated());
  }

  protected boardSummary(board: WaitingBoard): string {
    const projects = projectsOf(board.projects, board.task);
    return board.questions > 0 ? `${questionsWaiting(board.questions)} · ${projects}` : projects;
  }

  protected badgeOf(board: SettledBoard): string {
    return board.state === 'round answered' ? 'answered' : 'ended';
  }

  protected targetOf(stackedOn: string | null | undefined): string {
    return stackedOn ? ` · targets ${stackedOn}, not the base: merging it does not land the work` : '';
  }

  protected stoppedSince(stoppedAt: string): string {
    return stoppedOnAnErrorSince(stoppedAt, this.zone());
  }

  protected given(answer: AnsweredDecision): string {
    const option = answer.option ? `option ${answer.option}, ` : '';
    return `${option}in the ${answer.channel} at ${shipTime(answer.answeredAt, this.zone())}`;
  }

  private tickOff(call: string | null): void {
    if (!call || this.ticking()) {
      return;
    }
    this.refusal.set(null);
    this.ticking.set(call);
    this.api.tick(call).subscribe({
      next: () => this.ticked(),
      error: (refused: HttpErrorResponse) => this.refused(refused),
    });
  }

  private ticked(): void {
    this.ticking.set(null);
    this.settled.emit();
  }

  private refused(response: HttpErrorResponse): void {
    this.ticking.set(null);
    this.refusal.set(refusalOf(response));
  }
}

function boxOf(entry: ListEntry): BoxOfSteps | null {
  switch (entry.kind) {
    case 'delivery':
      return entry.delivery;
    case 'ticket':
      return entry.ticket;
    default:
      return null;
  }
}

function stillOpenIn(entries: ListEntry[], key: string | null): string | null {
  return entries.some((entry) => entry.key === key && opensFurther(entry)) ? key : null;
}

function firstStopperIn(entries: ListEntry[]): string | null {
  return entries.find(stopsAWorker)?.key ?? null;
}

function questionsWaiting(count: number): string {
  return count === 1 ? '1 question waiting' : `${count} questions waiting`;
}
