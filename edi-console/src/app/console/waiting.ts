import { DecisionCard, Sitrep, StepAfterLanding } from './sitrep';

export interface BoxOfSteps {
  call: string;
  steps: StepAfterLanding[];
}

export function waitingOn(sitrep: Sitrep | null): number {
  return sitrep ? cardsOffTheBoards(sitrep).length + sitrep.boards.length + sitrep.reviews.length + boxesOf(sitrep).length + sitrep.asks.length : 0;
}

export function stepsOpenIn(sitrep: Sitrep | null): number {
  return sitrep ? boxesOf(sitrep).reduce((open, box) => open + openStepsOf(box).length, 0) : 0;
}

export function openStepsOf(box: BoxOfSteps): StepAfterLanding[] {
  return box.steps.filter((step) => !step.done);
}

export function cardsOffTheBoards(sitrep: Sitrep): DecisionCard[] {
  const onABoard = new Set(sitrep.boards.flatMap((board) => board.decisions.map((decision) => decision.number)));
  return sitrep.decisions.filter((card) => !onABoard.has(card.number));
}

function boxesOf(sitrep: Sitrep): BoxOfSteps[] {
  return [...sitrep.mergedDeliveries, ...sitrep.tickets];
}
