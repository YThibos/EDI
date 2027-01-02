import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { CaptainsList } from './captains-list';
import { entriesOf } from './captains-list-entries';
import { Ask, DecisionCard, MergedDelivery, Sitrep, StepPiece, TaskLinks } from './sitrep';
import { quietTicket, ticketOfSevenSlicesInTwoProjects, walkThroughWaitingOn } from './merged-deliveries.fixture';
import { sitrepFixture } from './sitrep.fixture';

function prose(text: string): StepPiece {
  return { kind: 'text', text, href: null, anchor: null, address: null };
}

const LAMP = sitrepFixture().decisions[0];
const STOPPER: DecisionCard = { ...LAMP, number: 'D60', task: 'fit-socket', title: 'Which socket?', stops: 'EDI-31 Fit the lamp', raisedAt: '2026-10-15T04:10:00Z' };
const URGENT: DecisionCard = { ...LAMP, number: 'D61', task: 'storm-plan', title: 'Reef the sails?', urgent: true };
const BOARD = {
  number: '3',
  task: 'lamp-research',
  title: 'Research the lamp',
  projects: ['harness'],
  questions: 2,
  link: 'http://127.0.0.1:4387/session/1a2b3c',
  decisions: [],
};
const REVIEW_WITH_STEPS = {
  task: 'fit-lamp',
  title: 'Fit the lamp',
  projects: ['harness'],
  url: 'https://github.com/example-owner/harness/pull/13',
  afterLanding: { steps: ['Run edi up.', 'Restart the desktop core.'], landingOrder: 'Merges after #12.' },
  stoppedOnAnErrorAt: null,
};
const LAMP_STEPS: MergedDelivery = {
  call: 'steps:fit-lamp',
  task: 'fit-lamp',
  title: 'Fit the lamp',
  projects: ['harness'],
  steps: [
    { call: 'step:fit-lamp:1', task: 'fit-lamp', number: 1, kind: 'do', reason: null, text: 'Run edi up.', pieces: [prose('Run edi up.')], checklist: [], done: false, check: null, factUnreadable: null, waitsSince: null },
    {
      call: 'step:fit-lamp:2',
      task: 'fit-lamp',
      number: 2,
      kind: 'test',
      reason: null,
      text: 'Look at the gateway.',
      pieces: [prose('Look at the gateway.')],
      checklist: ['its lamp is green', 'its log is quiet'],
      done: false,
      check: null,
      factUnreadable: null,
      waitsSince: null,
    },
  ],
  notes: ['The old gateway stays in the store room.'],
  proven: [],
};
const LAMP_LINKS: TaskLinks = {
  key: 'EDI-31',
  tracker: 'https://tracker.example.org/browse/EDI-31',
  request: { url: 'https://github.com/example-owner/harness/pull/13', number: 13, state: 'merged', step: null },
  branch: null,
  board: 'http://127.0.0.1:4387/session/1a2b3c',
  report: '/api/tasks/fit-lamp/pages/report',
  decisions: [],
  filesAsLanded: 'https://github.com/example-owner/harness/blob/3333/',
};
const REVIEW_WITHOUT_STEPS = {
  task: 'paint-buoy',
  title: 'Paint the buoy',
  projects: ['harness'],
  url: 'https://github.com/example-owner/harness/pull/14',
  afterLanding: { steps: [], landingOrder: null },
  stoppedOnAnErrorAt: null,
};

const ASK: Ask = {
  title: 'Keep the tide files',
  projects: ['harbour'],
  step: {
    call: 'step:tide-files:2',
    task: 'tide-files',
    number: 2,
    kind: 'word',
    reason: 'server',
    text: 'Make the folder for the tide files.',
    pieces: [prose('Make the folder for the tide files.')],
    checklist: ['keep it empty'],
    done: false,
    check: null,
    factUnreadable: null,
    waitsSince: null,
  },
  where: [prose('the data disk of the test server')],
  undo: [prose('remove the folder')],
  answer: null,
  notes: ['The old files stay.'],
};

describe('CaptainsList', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<CaptainsList>;
  let settled: number;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CaptainsList);
    settled = 0;
    fixture.componentInstance.settled.subscribe(() => settled++);
  });

  afterEach(() => http.verify());

  it('lists what stops a worker first and says which work it stops, then the other decisions, the boards and the reviews', async () => {
    const list = await listed(everything());

    expect(texts(list, '.sr-entry__title')).toEqual([
      'D60 Which socket?',
      'D58 Which lamp?',
      'D61 Reef the sails?',
      'Research the lamp',
      'Fit the lamp',
      'Paint the buoy',
    ]);
    expect(texts(list, '.sr-entry__stops')).toEqual(['stops EDI-31 Fit the lamp']);
    expect(texts(list, '.sr-entry__sub')[0]).toBe('stops EDI-31 Fit the lamp · waiting 2 hours 7 minutes · harness');
    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['decision', 'decision', 'decision', 'board', 'review', 'review']);
  });

  it('words a board with open questions as research waiting for the captain\'s answers, and labels every entry as waiting on him', async () => {
    const list = await listed(everything());

    expect(texts(list, '.sr-entry__sub').filter((sub) => sub.startsWith('Research'))).toEqual([
      expect.stringMatching(/^Research waiting for your answers · /),
    ]);
    expect(texts(list, '.sr-entry__line > app-waits-on .sr-waits')).toEqual(Array(6).fill('on you'));
  });

  it('opens the first entry that stops a worker when the page opens, and only that one', async () => {
    const list = await listed(everything());

    expect(openEntries(list)).toEqual(['D60 Which socket?']);
    expect(list.querySelectorAll('app-decision-card')).toHaveLength(1);
    expect(list.querySelector('.sr-opt__rec')?.textContent).toBe('rec');
  });

  it('opens nothing by itself when nothing stops a worker', async () => {
    const list = await listed(sitrepFixture());

    expect(openEntries(list)).toEqual([]);
  });

  it('keeps one entry open at a time, and closes every entry again', async () => {
    const list = await listed(everything());

    await toggle(list, 'D58');
    expect(openEntries(list)).toEqual(['D58 Which lamp?']);

    await toggle(list, 'D58');
    expect(openEntries(list)).toEqual([]);
  });

  it('opens a review to the steps that remain after the merge and its merge order, and offers nothing to open on a review without them', async () => {
    const list = await listed(everything());

    expect(toggleOf(list, 'review:paint-buoy')).toBeNull();
    expect(toggleOf(list, 'board:3')).toBeNull();

    await toggle(list, 'review:fit-lamp');

    expect(texts(list, '.sr-entry__steps li')).toEqual(['Run edi up.', 'Restart the desktop core.']);
    expect(text(list, '.sr-entry__order')).toBe('Merges after #12.');
  });

  it('names the branch a stacked review targets, since merging it does not land the work on the base', async () => {
    const list = await listed(sitrepFixture({ decisions: [], reviews: [{ ...REVIEW_WITHOUT_STEPS, stackedOn: 'slice/buoys' }] }));

    expect(texts(list, '.sr-entry__sub')[0]).toBe('ready for your review · harness · targets slice/buoys, not the base: merging it does not land the work');
  });

  it('says a review whose worker stopped on an error is stopped since the local time of its stop', async () => {
    const list = await listed(sitrepFixture({ decisions: [], reviews: [{ ...REVIEW_WITHOUT_STEPS, stoppedOnAnErrorAt: '2026-12-03T18:35:00Z' }] }));

    expect(texts(list, '.sr-row__error')).toEqual(['stopped on an error since 19:35 CET']);
  });

  it('says nothing of an error stop on a review whose worker is at work', async () => {
    const list = await listed(sitrepFixture({ decisions: [], reviews: [REVIEW_WITHOUT_STEPS] }));

    expect(list.querySelector('.sr-row__error')).toBeNull();
  });

  it('draws no tick for a decision, a board or a review, since each leaves the list by itself once it is dealt with', async () => {
    const list = await listed(everything());

    expect(list.querySelectorAll('.sr-entry')).toHaveLength(6);
    expect(list.querySelectorAll('.sr-entry__tick')).toHaveLength(0);
    expect(list.querySelectorAll('.sr-entry__tick-gap')).toHaveLength(6);
  });

  it('lists the steps of a merged delivery as one folded box after the reviews, which the captain ticks off whole', async () => {
    const list = await listed(sitrepFixture({ decisions: [], mergedDeliveries: [LAMP_STEPS] }));
    const ticks = Array.from(list.querySelectorAll<HTMLInputElement>('.sr-entry__tick'));

    expect(texts(list, '.sr-entry__title')).toEqual(['Fit the lamp']);
    expect(texts(list, '.sr-entry__sub')).toEqual(['1 test · 1 to-do · 0 of 2 done · harness']);
    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['walk-through']);
    expect(list.querySelector('.sr-box')).toBeNull();
    expect(ticks.map((tick) => [tick.disabled, tick.indeterminate])).toEqual([[false, false]]);

    ticks[0].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/steps%3Afit-lamp/tick').flush("Ticked steps:fit-lamp off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('unfolds a box to each step with its kind as a word, its checklist under it and its own tick, then the ticket, request, board and report chips of its task and its notes folded', async () => {
    fixture.componentRef.setInput('links', { 'fit-lamp': LAMP_LINKS });
    const list = await listed(sitrepFixture({ decisions: [], mergedDeliveries: [LAMP_STEPS] }));

    await toggle(list, 'steps:fit-lamp');

    expect(texts(list, '.sr-box__no')).toEqual(['1', '2']);
    expect(texts(list, '.sr-box__kind')).toEqual(['do', 'test']);
    expect(texts(list, '.sr-box__text')).toEqual(['Run edi up.', 'Look at the gateway.']);
    expect(texts(list, '.sr-box__step:last-child .sr-box__checklist li')).toEqual(['its lamp is green', 'its log is quiet']);
    expect(texts(list, 'app-steps-box > app-link-chips .sr-chip')).toEqual(['EDI-31', '#13 · merged', 'board', 'report']);
    expect(list.querySelector<HTMLDetailsElement>('.sr-box__notes')!.open).toBe(false);
    expect(text(list, '.sr-box__notes summary')).toBe('Good to know · 1 note, nothing to tick');
    expect(texts(list, '.sr-box__notes li')).toEqual(['The old gateway stays in the store room.']);
    expect(list.querySelectorAll('.sr-box__notes input')).toHaveLength(0);

    list.querySelectorAll<HTMLInputElement>('.sr-box__tick')[1].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/step%3Afit-lamp%3A2/tick').flush("Ticked step:fit-lamp:2 off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('shows a partly ticked box with its tick half set, its done steps struck through and no tick left on them', async () => {
    const partly = { ...LAMP_STEPS, steps: [{ ...LAMP_STEPS.steps[0], done: true }, LAMP_STEPS.steps[1]] };
    const list = await listed(sitrepFixture({ decisions: [], mergedDeliveries: [partly] }));

    await toggle(list, 'steps:fit-lamp');
    const stepTicks = Array.from(list.querySelectorAll<HTMLInputElement>('.sr-box__tick'));

    expect(list.querySelector<HTMLInputElement>('.sr-entry__line > .sr-entry__tick')!.indeterminate).toBe(true);
    expect(texts(list, '.sr-entry__sub')).toEqual(['1 test · 1 to-do · 1 of 2 done · harness']);
    expect(texts(list, '.sr-box__step--done .sr-box__text')).toEqual(['Run edi up.']);
    expect(stepTicks.map((tick) => [tick.checked, tick.disabled])).toEqual([[true, true], [false, false]]);
  });

  it('gathers the slices of one ticket into one box titled by its key, naming its slices and the one still to merge', async () => {
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const list = await listed(sitrepFixture({ decisions: [], mergedDeliveries: [LAMP_STEPS], tickets: [ticket] }));

    expect(texts(list, '.sr-entry__title .sr-row__key')).toEqual(['HRB-36']);
    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['walk-through', 'walk-through']);
    expect(texts(list, '.sr-entry__sub')[1]).toBe('7 tests · 15 to-dos · 7 slices merged · 0 of 22 done · J7 the adopt step still to merge · quay + pier');
    expect(list.querySelectorAll('.sr-entry')[1].querySelectorAll('.sr-marks__mark')).toHaveLength(22);

    list.querySelectorAll<HTMLInputElement>('.sr-entry__tick')[1].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/ticket%3AHRB-36/tick').flush("Ticked ticket:HRB-36 off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('unfolds a ticket box to the tests of the feature, then its to-dos, each naming its slice and step, and one set of chips per slice', async () => {
    fixture.componentRef.setInput('links', { 'o1-quay': LAMP_LINKS, 'j7-pier': LAMP_LINKS });
    const list = await listed(sitrepFixture({ decisions: [], tickets: [ticketOfSevenSlicesInTwoProjects()] }));

    await toggle(list, 'ticket:HRB-36');

    expect(texts(list, '.sr-entry__body .sr-entry__k')).toEqual(['Tests of the feature', 'To do']);
    expect(texts(list, '.sr-box:first-of-type .sr-box__kind')).toEqual(Array(7).fill('test'));
    expect(texts(list, '.sr-box__from')[0]).toBe('O1 the quay pages rewritten for the new crane · step 1');
    expect(texts(list, '.sr-box__from')[7]).toBe('O1 the quay pages rewritten for the new crane · step 2');
    expect(list.querySelectorAll('.sr-box__no')).toHaveLength(0);
    expect(texts(list, '.sr-box__slice .sr-box__name')).toHaveLength(8);
    expect(texts(list, '.sr-box__slice .sr-box__pending')).toEqual(['still to merge']);
    expect(list.querySelectorAll('.sr-box__slice app-link-chips')).toHaveLength(8);
    expect(texts(list, '.sr-box__proven summary')).toEqual(['Proven before the merge · 1 check, nothing to tick']);
    expect(texts(list, '.sr-box__proven li')).toEqual(['O1 the quay pages rewritten for the new crane The crane stops at the quay edge - CraneTest']);
    expect(texts(list, '.sr-box__notes:not(.sr-box__proven) li')).toEqual(['O1 the quay pages rewritten for the new crane The old crane manual stays in the harbour office.']);

    list.querySelectorAll<HTMLInputElement>('.sr-box__tick')[3].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/step%3Aj1-pier%3A1/tick').flush("Ticked step:j1-pier:1 off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('groups what to look at before the checks, each step with its reason in front of it', async () => {
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const [first, second] = ticket.steps;
    const steps = [
      { ...first, kind: 'look' as const, reason: 'signed in' },
      { ...second, kind: 'check' as const },
    ];
    const list = await listed(sitrepFixture({ decisions: [], tickets: [{ ...ticket, steps }] }));

    await toggle(list, 'ticket:HRB-36');

    expect(texts(list, '.sr-entry__body .sr-entry__k')).toEqual(['To look at', 'Checks']);
    expect(texts(list, '.sr-box__kind')).toEqual(['look (signed in)', 'check']);
    expect(texts(list, '.sr-entry__sub')[0]).toContain('1 thing to look at · 1 check · 7 slices merged · 0 of 2 done');
  });

  it('shows a step listed before kinds existed after the to-dos, under its slice\'s name', async () => {
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const unmarked = {
      ...ticket.steps[0],
      call: 'step:o3a-quay:4',
      task: 'o3a-quay',
      number: 4,
      kind: 'unmarked' as const,
      reason: null,
      text: 'Read the old quay page.',
      pieces: [prose('Read the old quay page.')],
    };
    const list = await listed(sitrepFixture({ decisions: [], tickets: [{ ...ticket, steps: [...ticket.steps, unmarked] }] }));

    await toggle(list, 'ticket:HRB-36');

    expect(texts(list, '.sr-entry__body .sr-entry__k')).toEqual(['Tests of the feature', 'To do', 'O3a the quay reference pages']);
    expect(texts(list, '.sr-box:last-of-type .sr-box__text')).toEqual(['Read the old quay page.']);
    expect(texts(list, '.sr-entry__sub')[0]).toContain('7 tests · 15 to-dos · 1 step with no kind · 7 slices merged · 0 of 23 done');
  });

  it('keeps a ticket with nothing open and a slice still to merge as a quiet line at the foot of the list, with nothing to tick or open', async () => {
    const quiet = quietTicket(ticketOfSevenSlicesInTwoProjects());
    const list = await listed(sitrepFixture({ decisions: [], mergedDeliveries: [LAMP_STEPS], quietTickets: [quiet] }));
    const entries = Array.from(list.querySelectorAll<HTMLElement>('.sr-entry'));
    const quietLine = entries[entries.length - 1];

    expect(text(list, '.sr-list__quiet-head')).toBe('Nothing yours now · waits on slices still to merge');
    expect(quietLine.classList).toContain('sr-entry--quiet');
    expect(texts(quietLine, '.sr-entry__sub')).toEqual(['nothing yours now · J7 the adopt step still to merge · 22 steps ticked · not counted']);
    expect(texts(quietLine, '.sr-badge')).toEqual(['waits on slices']);
    expect(texts(quietLine, 'app-waits-on .sr-waits')).toEqual(['on a worker']);
    expect([quietLine.querySelector<HTMLInputElement>('.sr-entry__tick')!.checked, quietLine.querySelector<HTMLInputElement>('.sr-entry__tick')!.disabled]).toEqual([true, true]);
    expect(quietLine.querySelector('button.sr-entry__toggle')).toBeNull();
  });

  it('keeps a walk-through quiet while a slice is at work, and opens its stops to tick one by one on "Walk it now"', async () => {
    const waiting = walkThroughWaitingOn(ticketOfSevenSlicesInTwoProjects());
    const list = await listed(sitrepFixture({ decisions: [], quietTickets: [waiting] }));
    const quietLine = list.querySelector<HTMLElement>('.sr-entry--quiet')!;

    expect(texts(quietLine, '.sr-badge')).toEqual(['walk-through']);
    expect(texts(quietLine, '.sr-entry__sub')).toEqual(['7 things to look at · 7 slices merged · 0 of 7 done · J7 the adopt step still to merge · not counted']);
    expect(quietLine.querySelector('.sr-entry__line .sr-tick')).toBeNull();
    expect(quietLine.querySelector('.sr-box')).toBeNull();

    quietLine.querySelector<HTMLButtonElement>('.sr-entry__walk')!.click();
    await fixture.whenStable();

    expect(quietLine.querySelector('.sr-entry__walk')).toBeNull();
    expect(texts(quietLine, '.sr-box__kind')).toEqual(Array(7).fill('look (signed in)'));
    quietLine.querySelectorAll<HTMLInputElement>('.sr-box__tick')[1].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/step%3Ao3a-quay%3A1/tick').flush("Ticked step:o3a-quay:1 off the captain's list.\n");
    expect(settled).toBe(1);
  });

  it('says on the folded quiet line how much of the walk-through he walked already', async () => {
    const waiting = walkThroughWaitingOn(ticketOfSevenSlicesInTwoProjects());
    const walked = { ...waiting, steps: waiting.steps.map((step, index) => ({ ...step, done: index < 5 })) };
    const list = await listed(sitrepFixture({ decisions: [], quietTickets: [walked] }));

    expect(texts(list, '.sr-entry__sub')).toEqual(['7 things to look at · 7 slices merged · 5 of 7 done · J7 the adopt step still to merge · not counted']);
    expect(list.querySelectorAll('.sr-marks__mark--done')).toHaveLength(5);
  });

  it('shows the to-dos of a ticket at work as their own entry beside the quiet walk-through, each opening alone', async () => {
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const asks = { ...ticket, steps: ticket.steps.filter((step) => step.kind === 'do') };
    const list = await listed(sitrepFixture({ decisions: [], tickets: [asks], quietTickets: [walkThroughWaitingOn(ticket)] }));

    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['your word', 'walk-through']);

    list.querySelector<HTMLButtonElement>('.sr-entry__walk')!.click();
    await fixture.whenStable();

    expect(list.querySelectorAll('.sr-entry--open')).toHaveLength(1);
    expect(list.querySelector('.sr-entry--open')!.classList).toContain('sr-entry--quiet');
    expect(texts(list, '.sr-box__proven')).toHaveLength(1);
  });

  it('shows an unfolded ticket box that the captain ticks to a quiet line as a quiet line like any other, never as open', async () => {
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const list = await listed(sitrepFixture({ decisions: [], tickets: [ticket] }));
    await toggle(list, 'ticket:HRB-36');

    await listed(sitrepFixture({ decisions: [], quietTickets: [quietTicket(ticket)] }));

    expect(list.querySelector('.sr-entry--quiet')).not.toBeNull();
    expect(list.querySelectorAll('.sr-entry--open')).toHaveLength(0);
  });

  it('shows under a step what my own check found when it failed, could not be made or was put back', async () => {
    const [first, second] = LAMP_STEPS.steps;
    const at = '2026-10-15T05:30:00Z';
    const list = await listed(
      sitrepFixture({
        decisions: [],
        mergedDeliveries: [
          {
            ...LAMP_STEPS,
            steps: [
              { ...first, check: { outcome: 'failed', command: 'edi health', answer: 'the core is stopped', because: null, at } },
              { ...second, check: { outcome: 'not-checked', command: null, answer: null, because: 'The gateway is behind your sign-in.', at } },
              { ...second, call: 'step:fit-lamp:3', number: 3, check: { outcome: 'put-back', command: 'curl gateway', answer: '200', because: null, at } },
            ],
          },
        ],
      }),
    );

    await toggle(list, 'steps:fit-lamp');

    expect(texts(list, '.sr-evidence__outcome')).toEqual([
      'I ran it and it failed · 07:30 CEST',
      'I could not check it · 07:30 CEST',
      'I ran it and it passed · 07:30 CEST',
    ]);
    expect(texts(list, '.sr-evidence__command')).toEqual(['edi health', 'curl gateway']);
    expect(texts(list, '.sr-evidence__answer')).toEqual(['the core is stopped', '200']);
    expect(texts(list, '.sr-evidence__because')).toEqual(['The gateway is behind your sign-in.', 'You put it back, so only your tick closes it.']);
    expect(texts(list, '.sr-entry__sub')).toEqual(['2 tests · 1 to-do · 0 of 3 done · harness']);
  });

  it('says under a step that its fact cannot be read, that it was met when it was put back, and how long a step no fact judges has waited', async () => {
    const [first, second] = LAMP_STEPS.steps;
    const since = '2026-10-12T05:30:00Z';
    const shownBy = 'machine.yaml in the config directory holds walkThrough.mostStops = 12';
    const list = await listed(
      sitrepFixture({
        decisions: [],
        generated: '2026-10-15T05:30:00Z',
        mergedDeliveries: [
          {
            ...LAMP_STEPS,
            steps: [
              { ...first, factUnreadable: 'the repository is unreachable', waitsSince: since },
              second,
              { ...second, call: 'step:fit-lamp:3', number: 3, waitsSince: since, check: { outcome: 'put-back', command: null, answer: null, because: shownBy, at: since } },
            ],
          },
        ],
      }),
    );

    await toggle(list, 'steps:fit-lamp');

    expect(texts(list, '.sr-box__unreadable')).toEqual(['I cannot read whether it is met: the repository is unreachable']);
    expect(texts(list, '.sr-box__from')).toEqual(['waiting for 3 days', 'waiting for 3 days']);
    expect(text(list, '.sr-evidence__outcome')).toContain('I read it and it is met');
    expect(texts(list, '.sr-evidence__because')).toEqual(['You put it back, so only your tick closes it.', shownBy]);
    expect(list.querySelector('.sr-evidence__command')).toBeNull();
  });

  it('asks for his word in an entry of its own, after the boxes and before the quiet lines, that says what, where and how to undo it', async () => {
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const list = await listed(sitrepFixture({ decisions: [], tickets: [ticket], asks: [ASK], quietTickets: [{ ...quietTicket(ticket), call: 'ticket:HRB-37' }] }));
    const entry = list.querySelectorAll<HTMLElement>('.sr-entry')[1];

    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['walk-through', 'your word', 'waits on slices']);
    expect(text(entry, '.sr-entry__title')).toBe('Make the folder for the tide files.');
    expect(texts(entry, '.sr-entry__sub')).toEqual(['server · after the merge of Keep the tide files · harbour']);
    expect(texts(entry, '.sr-ask__k')).toEqual(['where', 'undo']);
    expect(texts(entry, '.sr-ask__v')).toEqual(['the data disk of the test server', 'remove the folder']);
    expect(texts(entry, '.sr-ask__checklist li')).toEqual(['keep it empty']);
    expect(texts(entry, '.sr-ask__offers button')).toEqual(['Do it', 'I do it myself', 'Not now']);
    expect(texts(entry, '.sr-ask__notes li')).toEqual(['The old files stay.']);
    expect(entry.querySelector('.sr-entry__tick')).toBeNull();
    expect(entry.querySelector('button.sr-entry__toggle')).toBeNull();
  });

  it.each([
    ['Do it', 'do-it'],
    ['I do it myself', 'myself'],
    ['Not now', 'not-now'],
  ])('records "%s" as his answer to that one ask', async (label, answer) => {
    const list = await listed(sitrepFixture({ decisions: [], asks: [ASK] }));

    await offer(list, label);
    expect(Array.from(list.querySelectorAll<HTMLButtonElement>('.sr-ask__offers button')).every((button) => button.disabled)).toBe(true);
    const request = http.expectOne('/api/calls/step%3Atide-files%3A2/answer');
    expect(request.request.body).toEqual({ answer });
    request.flush('Recorded.\n');

    expect(settled).toBe(1);
  });

  it('keeps an act he does himself on the list with a tick and the other two answers', async () => {
    const list = await listed(sitrepFixture({ decisions: [], asks: [{ ...ASK, answer: 'myself' }] }));

    expect(text(list, '.sr-entry__stops')).toBe('you do it yourself, so tick it once it is done');
    expect(texts(list, '.sr-ask__offers button')).toEqual(['Do it', 'Not now']);

    list.querySelector<HTMLInputElement>('.sr-entry__tick')!.click();
    await fixture.whenStable();
    http.expectOne('/api/calls/step%3Atide-files%3A2/tick').flush("Ticked step:tide-files:2 off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('keeps an ask he said not now to as a quiet line under a heading of its own, with the other two answers', async () => {
    const quiet = quietTicket(ticketOfSevenSlicesInTwoProjects());
    const list = await listed(sitrepFixture({ decisions: [], quietTickets: [quiet], asksPutOff: [{ ...ASK, answer: 'not-now' }] }));
    const entry = list.querySelectorAll<HTMLElement>('.sr-entry')[1];

    expect(texts(list, '.sr-list__quiet-head')).toEqual(['Nothing yours now · waits on slices still to merge', 'You said not now · waits until you answer it again']);
    expect(entry.classList).toContain('sr-entry--quiet');
    expect(texts(entry, '.sr-badge')).toEqual(['your word']);
    expect(texts(entry, 'app-waits-on .sr-waits')).toEqual(['on you']);
    expect(texts(entry, '.sr-ask__offers button')).toEqual(['Do it', 'I do it myself']);
    expect(entry.querySelector('.sr-entry__tick')).toBeNull();
  });

  it('says what the delivery note leaves unsaid, and what the last try of the act found', async () => {
    const at = '2026-10-15T05:30:00Z';
    const check = { outcome: 'put-back' as const, command: 'ls /data', answer: 'tides', because: null, at };
    const list = await listed(sitrepFixture({ decisions: [], asks: [{ ...ASK, where: [], undo: [], step: { ...ASK.step, check } }] }));

    expect(texts(list, '.sr-ask__unsaid')).toEqual(['the delivery note does not say', 'the delivery note does not say']);
    expect(texts(list, '.sr-evidence__command')).toEqual(['ls /data']);
    expect(texts(list, '.sr-evidence__because')).toEqual(['You put it back on your list.']);
  });

  it('says under an ask that its fact cannot be read and how long it has waited', async () => {
    const step = { ...ASK.step, factUnreadable: 'the repository is unreachable', waitsSince: '2026-10-12T05:30:00Z' };
    const list = await listed(sitrepFixture({ decisions: [], generated: '2026-10-15T05:30:00Z', asks: [{ ...ASK, step }] }));

    expect(texts(list, '.sr-ask__unreadable')).toEqual(['I cannot read whether it is met: the repository is unreachable']);
    expect(texts(list, '.sr-ask__waited')).toEqual(['waiting for 3 days']);
  });

  it('says why an answer to an ask did not land, and offers the answers again', async () => {
    const list = await listed(sitrepFixture({ decisions: [], asks: [ASK] }));

    await offer(list, 'Do it');
    http.expectOne('/api/calls/step%3Atide-files%3A2/answer').flush('tide-files has no open step 2.\n', { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();

    expect(text(list, '.sr-ask__refusal')).toContain('tide-files has no open step 2.');
    expect(list.querySelector<HTMLButtonElement>('.sr-ask__offers button')!.disabled).toBe(false);
    expect(settled).toBe(0);
  });

  it('says why a tick did not land', async () => {
    const list = await listed(sitrepFixture({ decisions: [], mergedDeliveries: [LAMP_STEPS] }));

    list.querySelector<HTMLInputElement>('.sr-entry__tick')!.click();
    await fixture.whenStable();
    http.expectOne('/api/calls/steps%3Afit-lamp/tick').flush('fit-lamp has no step after the merge waiting on the captain.\n', { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();

    expect(text(list, '.sr-list__refusal')).toBe('fit-lamp has no step after the merge waiting on the captain.');
    expect(settled).toBe(0);
  });

  function everything(): Sitrep {
    return sitrepFixture({
      decisions: [LAMP, URGENT, STOPPER],
      boards: [BOARD],
      reviews: [REVIEW_WITH_STEPS, REVIEW_WITHOUT_STEPS],
    });
  }

  async function listed(sitrep: Sitrep): Promise<HTMLElement> {
    fixture.componentRef.setInput('entries', entriesOf(sitrep));
    fixture.componentRef.setInput('zone', sitrep.zone);
    fixture.componentRef.setInput('generated', sitrep.generated);
    await fixture.whenStable();
    return fixture.nativeElement;
  }

  async function offer(list: HTMLElement, label: string): Promise<void> {
    Array.from(list.querySelectorAll<HTMLButtonElement>('.sr-ask__offers button'))
      .find((button) => button.textContent?.trim() === label)!
      .click();
    await fixture.whenStable();
  }

  async function toggle(list: HTMLElement, key: string): Promise<void> {
    toggleOf(list, key)!.click();
    await fixture.whenStable();
  }
});

function toggleOf(list: HTMLElement, key: string): HTMLButtonElement | null {
  return list.querySelector<HTMLButtonElement>(`.sr-entry__toggle[aria-label$=" ${key}"]`);
}

function openEntries(list: HTMLElement): string[] {
  return texts(list, '.sr-entry--open .sr-entry__title');
}

function text(list: HTMLElement, selector: string): string {
  return list.querySelector(selector)?.textContent?.trim() ?? '';
}

function texts(list: HTMLElement, selector: string): string[] {
  return Array.from(list.querySelectorAll(selector)).map((element) => element.textContent?.replace(/\s+/g, ' ').trim() ?? '');
}
