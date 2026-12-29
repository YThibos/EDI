import { Sitrep, WaitsOn } from './sitrep';

export const ON_A_WORKER: WaitsOn = { party: 'worker', name: null, since: '2026-10-15T05:00:00Z', stale: false };
export const ON_YOU: WaitsOn = { party: 'captain', name: null, since: '2026-10-14T09:00:00Z', stale: false };

export function sitrepFixture(changes: Partial<Sitrep> = {}): Sitrep {
  return {
    schema: 'edi-sitrep.v1',
    generated: '2026-10-15T06:17:35.120Z',
    zone: 'Europe/Brussels',
    machine: 'laptop',
    address: 'Commander',
    presence: { mode: 'quiet', demo: false, words: 'quiet since 2026-10-15 08:00 CEST, after a stretch without a typed message' },
    speech: { state: 'off', since: '2026-10-15T06:00:00Z', words: '' },
    usageLimit: null,
    decisions: [
      {
        number: 'D58',
        task: 'lamp-choice',
        projects: ['harness'],
        title: 'Which lamp?',
        context: 'Both work; one is simpler.',
        options: [
          { key: 'A', text: 'The simple way' },
          { key: 'B', text: 'The thorough way' },
        ],
        recommended: { key: 'A', why: 'it is enough' },
        urgent: false,
        raisedAt: '2026-10-15T06:00:00Z',
        stops: null,
      },
    ],
    boards: [],
    reviews: [],
    mergedDeliveries: [],
    tickets: [],
    quietTickets: [],
    workerQuestions: [],
    dealtWith: {
      decisions: [
        {
          call: 'D57',
          number: 'D57',
          task: 'horn-choice',
          projects: [],
          title: 'Which horn?',
          verbatim: 'B, and tune it lower',
          option: 'B',
          channel: 'console',
          answeredAt: '2026-10-15T05:40:00Z',
        },
      ],
      boards: [],
      reviews: [],
    },
    atWork: [
      {
        task: 'fit-lamp',
        key: 'EDI-31',
        title: 'Fit the lamp',
        kind: 'ship',
        projects: ['harness', 'garden'],
        state: 'working',
        doing: 'pipeline review',
        draft: null,
        comingBack: null,
        limitResetsAt: null,
        stoppedOnAnErrorAt: null,
        waitsOn: ON_A_WORKER,
      },
    ],
    plansAtWork: [],
    waitingOnOthers: [],
    standingStill: [],
    plansStandingStill: [],
    researchDone: [],
    landed: [
      {
        task: 'paint-buoy',
        title: 'Paint the buoy',
        kind: 'ship',
        projects: ['harness'],
        landedAt: '2026-10-14T16:02:00Z',
        draft: 'https://github.com/example-owner/harness/pull/12',
        outcome: 'landed',
      },
    ],
    landedTotal: 1,
    charted: [
      { task: 'tune-horn', title: 'Tune the horn', kind: 'ship', projects: ['harness'], waiting: 'deferred until 2026-11-01', waitsOn: ON_YOU },
      { task: 'scrub-deck', title: 'Scrub the deck', kind: 'ship', projects: ['harness'], waiting: null, waitsOn: { party: 'worker', name: null, since: '2026-10-12T08:00:00Z', stale: false } },
    ],
    chartedTotal: 23,
    ...changes,
  };
}
