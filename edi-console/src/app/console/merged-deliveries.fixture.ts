import { MergedDelivery, Sitrep, WaitingBoard } from './sitrep';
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
  call: `board:${index + 1}`,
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
    dealtWith: { decisions: [], boards: [], reviews: [] },
  });
}

export function withStepDone(sitrep: Sitrep, call: string): Sitrep {
  return {
    ...sitrep,
    mergedDeliveries: sitrep.mergedDeliveries.map((delivery) => ({
      ...delivery,
      steps: delivery.steps.map((step) => (step.call === call ? { ...step, done: true } : step)),
    })),
  };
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
    steps: Array.from({ length: steps }, (_, index) => ({
      call: `step:${task}:${index + 1}`,
      number: index + 1,
      text: `Check part ${index + 1} of ${task} on the test harbour.`,
      pieces: [{ kind: 'text', text: `Check part ${index + 1} of ${task} on the test harbour.`, href: null, anchor: null, address: null }],
      done: false,
    })),
  };
}
