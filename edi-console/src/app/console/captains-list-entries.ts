import { DecisionCard, MergedDelivery, ReadyForReview, Sitrep, Ticket, WaitingBoard } from './sitrep';
import { walkThroughWaits } from './steps-box-words';
import { cardsOffTheBoards } from './waiting';

export type ListEntry =
  | { kind: 'decision'; key: string; card: DecisionCard }
  | { kind: 'board'; key: string; board: WaitingBoard }
  | { kind: 'review'; key: string; review: ReadyForReview }
  | { kind: 'delivery'; key: string; delivery: MergedDelivery }
  | { kind: 'ticket'; key: string; ticket: Ticket }
  | { kind: 'quiet-ticket'; key: string; ticket: Ticket };

export function entriesOf(sitrep: Sitrep): ListEntry[] {
  const decisions = cardsOffTheBoards(sitrep).map(decisionEntry);
  return [
    ...decisions.filter(stopsAWorker),
    ...decisions.filter((entry) => !stopsAWorker(entry)),
    ...sitrep.boards.map(boardEntry),
    ...sitrep.reviews.map(reviewEntry),
    ...sitrep.mergedDeliveries.map(deliveryEntry),
    ...sitrep.tickets.map(ticketEntry),
    ...sitrep.quietTickets.map(quietTicketEntry),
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
      return false;
  }
}

export function canBeTicked(entry: ListEntry): boolean {
  return entry.kind === 'delivery' || entry.kind === 'ticket';
}

export function hasATick(entry: ListEntry): boolean {
  return canBeTicked(entry) || (entry.kind === 'quiet-ticket' && !walkThroughWaits(entry.ticket));
}

export function isQuiet(entry: ListEntry): boolean {
  return entry.kind === 'quiet-ticket';
}

export function callOf(entry: ListEntry): string | null {
  switch (entry.kind) {
    case 'delivery':
      return entry.delivery.call;
    case 'ticket':
      return entry.ticket.call;
    case 'decision':
    case 'board':
    case 'review':
    case 'quiet-ticket':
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

function quietTicketEntry(ticket: Ticket): ListEntry {
  return { kind: 'quiet-ticket', key: `walk-through:${ticket.key}`, ticket };
}
