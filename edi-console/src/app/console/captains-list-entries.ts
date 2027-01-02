import { Ask, DecisionCard, MergedDelivery, ReadyForReview, Sitrep, Ticket, WaitingBoard } from './sitrep';
import { walkThroughWaits } from './steps-box-words';
import { cardsOffTheBoards } from './waiting';

export type ListEntry =
  | { kind: 'decision'; key: string; card: DecisionCard }
  | { kind: 'board'; key: string; board: WaitingBoard }
  | { kind: 'review'; key: string; review: ReadyForReview }
  | { kind: 'delivery'; key: string; delivery: MergedDelivery }
  | { kind: 'ticket'; key: string; ticket: Ticket }
  | { kind: 'ask'; key: string; ask: Ask }
  | { kind: 'quiet-ticket'; key: string; ticket: Ticket }
  | { kind: 'ask-put-off'; key: string; ask: Ask };

export function entriesOf(sitrep: Sitrep): ListEntry[] {
  const decisions = cardsOffTheBoards(sitrep).map(decisionEntry);
  return [
    ...decisions.filter(stopsAWorker),
    ...decisions.filter((entry) => !stopsAWorker(entry)),
    ...sitrep.boards.map(boardEntry),
    ...sitrep.reviews.map(reviewEntry),
    ...sitrep.mergedDeliveries.map(deliveryEntry),
    ...sitrep.tickets.map(ticketEntry),
    ...sitrep.asks.map(askEntry),
    ...sitrep.quietTickets.map(quietTicketEntry),
    ...sitrep.asksPutOff.map(askPutOffEntry),
  ];
}

export function stopsAWorker(entry: ListEntry): boolean {
  return entry.kind === 'decision' && !!entry.card.stops;
}

export function opensFurther(entry: ListEntry): boolean {
  switch (entry.kind) {
    case 'decision':
    case 'delivery':
    case 'ticket':
      return true;
    case 'review':
      return entry.review.afterLanding.steps.length > 0 || !!entry.review.afterLanding.landingOrder;
    case 'quiet-ticket':
      return walkThroughWaits(entry.ticket);
    case 'board':
    case 'ask':
    case 'ask-put-off':
      return false;
  }
}

export function canBeTicked(entry: ListEntry): boolean {
  return callOf(entry) !== null;
}

export function hasATick(entry: ListEntry): boolean {
  return canBeTicked(entry) || (entry.kind === 'quiet-ticket' && !walkThroughWaits(entry.ticket));
}

export function isQuiet(entry: ListEntry): boolean {
  return quietHeadOf(entry) !== null;
}

export function quietHeadOf(entry: ListEntry): string | null {
  switch (entry.kind) {
    case 'quiet-ticket':
      return 'Nothing yours now · waits on slices still to merge';
    case 'ask-put-off':
      return 'You said not now · waits until you answer it again';
    default:
      return null;
  }
}

export function callOf(entry: ListEntry): string | null {
  switch (entry.kind) {
    case 'delivery':
      return entry.delivery.call;
    case 'ticket':
      return entry.ticket.call;
    case 'ask':
      return entry.ask.answer === 'myself' ? entry.ask.step.call : null;
    case 'decision':
    case 'board':
    case 'review':
    case 'quiet-ticket':
    case 'ask-put-off':
      return null;
  }
}

function decisionEntry(card: DecisionCard): ListEntry {
  return { kind: 'decision', key: card.number, card };
}

function boardEntry(board: WaitingBoard): ListEntry {
  return { kind: 'board', key: `board:${board.number}`, board };
}

function reviewEntry(review: ReadyForReview): ListEntry {
  return { kind: 'review', key: `review:${review.task}`, review };
}

function deliveryEntry(delivery: MergedDelivery): ListEntry {
  return { kind: 'delivery', key: delivery.call, delivery };
}

function ticketEntry(ticket: Ticket): ListEntry {
  return { kind: 'ticket', key: ticket.call, ticket };
}

function askEntry(ask: Ask): ListEntry {
  return { kind: 'ask', key: ask.step.call, ask };
}

function askPutOffEntry(ask: Ask): ListEntry {
  return { kind: 'ask-put-off', key: ask.step.call, ask };
}

function quietTicketEntry(ticket: Ticket): ListEntry {
  return { kind: 'quiet-ticket', key: `walk-through:${ticket.key}`, ticket };
}
