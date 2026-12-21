import { StepAfterLanding, StepKind, Ticket } from './sitrep';
import { BoxOfSteps, openStepsOf } from './waiting';

export interface StepGroup {
  heading: string;
  steps: StepAfterLanding[];
}

const KIND_WORDS: Record<StepKind, string> = { test: 'test', do: 'do', unmarked: '' };

export function kindsOf(box: BoxOfSteps): string {
  return [
    counted(stepsOfKind(box.steps, 'test').length, 'test', 'tests'),
    counted(stepsOfKind(box.steps, 'do').length, 'to-do', 'to-dos'),
    counted(stepsOfKind(box.steps, 'unmarked').length, 'step with no kind', 'steps with no kind'),
  ]
    .filter((part) => part !== null)
    .join(' · ');
}

export function doneOf(box: BoxOfSteps): string {
  return `${box.steps.length - openStepsOf(box).length} of ${box.steps.length} done`;
}

export function kindWordOf(step: StepAfterLanding): string {
  return KIND_WORDS[step.kind];
}

export function stepGroupsOf(ticket: Ticket): StepGroup[] {
  return [
    { heading: 'Tests of the feature', steps: stepsOfKind(ticket.steps, 'test') },
    { heading: 'To do', steps: stepsOfKind(ticket.steps, 'do') },
    ...ticket.slices.map((slice) => ({ heading: slice.name, steps: stepsOfKind(ticket.steps, 'unmarked').filter((step) => step.task === slice.task) })),
  ].filter((group) => group.steps.length > 0);
}

export function sliceNameOf(ticket: Ticket, task: string): string {
  return ticket.slices.find((slice) => slice.task === task)?.name ?? task;
}

export function sliceNamesOf(ticket: Ticket): string {
  return ticket.slices.map((slice) => slice.name).join(' · ');
}

export function stillToBeMergedIn(ticket: Ticket): string | null {
  const names = ticket.slices.filter((slice) => slice.stillToBeMerged).map((slice) => slice.name);
  return names.length ? `${names.join(', ')} still to merge` : null;
}

export function stepsTicked(ticket: Ticket): string {
  return `${plural(ticket.steps.length, 'step', 'steps')} ticked`;
}

function stepsOfKind(steps: StepAfterLanding[], kind: StepKind): StepAfterLanding[] {
  return steps.filter((step) => step.kind === kind);
}

function counted(count: number, one: string, many: string): string | null {
  return count === 0 ? null : plural(count, one, many);
}

function plural(count: number, one: string, many: string): string {
  return count === 1 ? `1 ${one}` : `${count} ${many}`;
}
