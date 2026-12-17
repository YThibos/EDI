import { DecisionCard, MergedDelivery, Sitrep, StepAfterLanding } from './sitrep';

export function waitingOn(sitrep: Sitrep | null): number {
  return sitrep ? cardsOffTheBoards(sitrep).length + sitrep.boards.length + sitrep.reviews.length + sitrep.mergedDeliveries.length : 0;
}

export function stepsOpenIn(sitrep: Sitrep | null): number {
  return sitrep ? sitrep.mergedDeliveries.reduce((open, delivery) => open + openStepsOf(delivery).length, 0) : 0;
}

export function openStepsOf(delivery: MergedDelivery): StepAfterLanding[] {
  return delivery.steps.filter((step) => !step.done);
}

export function cardsOffTheBoards(sitrep: Sitrep): DecisionCard[] {
  const onABoard = new Set(sitrep.boards.flatMap((board) => board.decisions.map((decision) => decision.number)));
  return sitrep.decisions.filter((card) => !onABoard.has(card.number));
}
