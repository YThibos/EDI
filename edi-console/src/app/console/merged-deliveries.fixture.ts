import { MergedDelivery, Proof, Sitrep, StepAfterLanding, StepKind, StepPiece, Ticket, WaitingBoard } from './sitrep';
import { sitrepFixture } from './sitrep.fixture';

const DELIVERIES: [task: string, title: string, project: string, steps: number][] = [
  ['light-the-harbour', 'HRB-12 Light the harbour from one switch', 'lighthouse', 16],
  ['fit-lamp', 'HRB-14 Fit the lamp on the north pier', 'harness', 11],
  ['paint-buoy', 'HRB-15 Paint the buoys in the shipping colours', 'harness', 5],
  ['tune-horn', 'HRB-21 Tune the fog horn to the new pitch', 'lighthouse', 3],
  ['oil-gate', 'HRB-21 Oil the lock gate before the rain', 'lighthouse', 3],
  ['scrub-deck', 'HRB-30 Scrub the deck of the pilot boat', 'harness', 2],
  ['coil-ropes', 'HRB-30 Coil the mooring ropes by length', 'harness', 2],
  ['chart-reef', 'HRB-33 Chart the reef off the east cape', 'lighthouse', 2],
  ['mend-net', 'HRB-33 Mend the nets of the night crew', 'harness', 1],
  ['ring-bell', 'HRB-40 Ring the bell at every change of watch', 'lighthouse', 1],
  ['stow-flags', 'HRB-40 Stow the signal flags in the new locker', 'harness', 1],
  ['seal-hatch', 'HRB-41 Seal the hatch of the lamp room', 'lighthouse', 2],
  ['log-tides', 'HRB-41 Log the tides in the harbour book', 'harness', 1],
];

const BOARDS: WaitingBoard[] = ['lamp-research', 'bell-research', 'reef-research'].map((task, index) => ({
  number: String(index + 1),
  task,
  title: `Research for ${task}`,
  projects: ['harness'],
  questions: 2,
  link: `http://127.0.0.1:4387/session/${task}`,
  decisions: [],
}));

export function listMeasuredOnTheEighthOfDecember(): Sitrep {
  return sitrepFixture({
    decisions: [],
    boards: BOARDS,
    mergedDeliveries: DELIVERIES.map(([task, title, project, steps]) => mergedDelivery(task, title, project, steps)),
  });
}

const SEVEN_SLICES: [task: string, name: string, project: string, steps: number][] = [
  ['o1-quay', 'O1 the quay pages rewritten for the new crane', 'quay', 5],
  ['o3a-quay', 'O3a the quay reference pages', 'quay', 3],
  ['o3b-quay', 'O3b the quay cheat sheet', 'quay', 3],
  ['j1-pier', 'J1 the pier profile', 'pier', 2],
  ['j2-pier', 'J2 the pier lamps', 'pier', 3],
  ['j3-pier', 'J3 the pier proof run', 'pier', 4],
  ['j6-pier', 'J6 the pier gate', 'pier', 2],
];

const CRANE_PROOF: Proof = { pieces: [prose('The crane stops at the quay edge - '), code('CraneTest')] };
const CRANE_NOTE = 'The old crane manual stays in the harbour office.';

export function ticketOfSevenSlicesInTwoProjects(): Ticket {
  const steps = SEVEN_SLICES.flatMap(([task, , , count]) => stepsOf(task, count));
  return {
    call: 'ticket:HRB-36',
    key: 'HRB-36',
    projects: ['quay', 'pier'],
    slices: [
      ...SEVEN_SLICES.map(([task, name]) => ({ task, name, stillToBeMerged: false, notes: task === 'o1-quay' ? [CRANE_NOTE] : [], proven: task === 'o1-quay' ? [CRANE_PROOF] : [] })),
      { task: 'j7-pier', name: 'J7 the adopt step', stillToBeMerged: true, notes: [], proven: [] },
    ],
    steps: [...steps.filter((step) => step.kind === 'test'), ...steps.filter((step) => step.kind === 'do')],
  };
}

export function quietTicket(ticket: Ticket): Ticket {
  return { ...ticket, steps: ticket.steps.map((step) => ({ ...step, done: true })) };
}

export function walkThroughWaitingOn(ticket: Ticket): Ticket {
  return { ...ticket, steps: ticket.steps.filter((step) => step.kind === 'test').map((step) => ({ ...step, kind: 'look' as const, reason: 'signed in' })) };
}

export function withStepDone(sitrep: Sitrep, call: string): Sitrep {
  return {
    ...sitrep,
    mergedDeliveries: sitrep.mergedDeliveries.map((delivery) => ({ ...delivery, steps: doneIn(delivery.steps, call) })),
    tickets: sitrep.tickets.map((ticket) => ({ ...ticket, steps: doneIn(ticket.steps, call) })),
  };
}

function doneIn(steps: StepAfterLanding[], call: string): StepAfterLanding[] {
  return steps.map((step) => (step.call === call ? { ...step, done: true } : step));
}

export function withoutDelivery(sitrep: Sitrep, call: string): Sitrep {
  return { ...sitrep, mergedDeliveries: sitrep.mergedDeliveries.filter((delivery) => delivery.call !== call) };
}

function mergedDelivery(task: string, title: string, project: string, steps: number): MergedDelivery {
  return {
    call: `steps:${task}`,
    task,
    title,
    projects: [project],
    steps: stepsOf(task, steps),
    notes: [],
    proven: [],
  };
}

function stepsOf(task: string, count: number): StepAfterLanding[] {
  return Array.from({ length: count }, (_, index) => ({
    call: `step:${task}:${index + 1}`,
    task,
    number: index + 1,
    kind: kindOfStep(index),
    reason: null,
    text: `Check part ${index + 1} of ${task} on the test harbour.`,
    pieces: [prose(`Check part ${index + 1} of ${task} on the test harbour.`)],
    checklist: [],
    done: false,
    check: null,
    factUnreadable: null,
    waitsSince: null,
  }));
}

function kindOfStep(index: number): StepKind {
  return index === 0 ? 'test' : 'do';
}

function code(text: string): StepPiece {
  return { kind: 'code', text, href: null, anchor: null, address: null };
}

function prose(text: string): StepPiece {
  return { kind: 'text', text, href: null, anchor: null, address: null };
}
