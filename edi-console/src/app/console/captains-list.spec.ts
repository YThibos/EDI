import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { CaptainsList } from './captains-list';
import { entriesOf } from './captains-list-entries';
import { DecisionCard, MergedDelivery, Sitrep, StepPiece, TaskLinks } from './sitrep';
import { sitrepFixture } from './sitrep.fixture';

function prose(text: string): StepPiece {
  return { kind: 'text', text, href: null, anchor: null, address: null };
}

const LAMP = sitrepFixture().decisions[0];
const STOPPER: DecisionCard = { ...LAMP, number: 'D60', task: 'fit-socket', title: 'Which socket?', stops: 'EDI-31 Fit the lamp', raisedAt: '2026-10-15T04:10:00Z' };
const URGENT: DecisionCard = { ...LAMP, number: 'D61', task: 'storm-plan', title: 'Reef the sails?', urgent: true };
const BOARD = {
  call: 'board:3',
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
};
const LAMP_STEPS: MergedDelivery = {
  call: 'steps:fit-lamp',
  task: 'fit-lamp',
  title: 'Fit the lamp',
  projects: ['harness'],
  steps: [
    { call: 'step:fit-lamp:1', number: 1, text: 'Run edi up.', pieces: [prose('Run edi up.')], done: false },
    { call: 'step:fit-lamp:2', number: 2, text: 'Restart the gateway.', pieces: [prose('Restart the gateway.')], done: false },
  ],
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

  it('lists what stops a worker first and says which work it stops, then the other decisions, the boards, the reviews and what is dealt with', async () => {
    const list = await listed(everything());

    expect(texts(list, '.sr-entry__title')).toEqual([
      'D60 Which socket?',
      'D58 Which lamp?',
      'D61 Reef the sails?',
      'Board for Research the lamp',
      'Fit the lamp',
      'Paint the buoy',
      'D57 Which horn?',
    ]);
    expect(texts(list, '.sr-entry__stops')).toEqual(['stops EDI-31 Fit the lamp']);
    expect(texts(list, '.sr-entry__sub')[0]).toBe('stops EDI-31 Fit the lamp · waiting 2 hours 7 minutes · harness');
    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['decision', 'decision', 'urgent', 'board', 'review', 'review', 'answered']);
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

    await toggle(list, 'D57');
    expect(openEntries(list)).toEqual(['D57 Which horn?']);
    expect(text(list, '.sr-entry__body .sr-ctx__v')).toBe('B, and tune it lower');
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

  it('lets the captain tick only what is dealt with, and tells the page once the tick is stored', async () => {
    const list = await listed(everything());
    const ticks = Array.from(list.querySelectorAll<HTMLInputElement>('.sr-entry__tick'));

    expect(ticks.map((tick) => tick.disabled)).toEqual([true, true, true, true, true, true, false]);

    ticks[6].click();
    await fixture.whenStable();
    const tick = http.expectOne('/api/calls/D57/tick');
    expect(tick.request.method).toBe('POST');
    expect(tick.request.headers.get('X-EDI-Console')).toBe('1');
    tick.flush('Ticked D57 off the captain\'s list.\n');

    expect(settled).toBe(1);
  });

  it('lists the steps of a merged delivery as one folded box after the reviews, which the captain ticks off whole', async () => {
    const list = await listed(sitrepFixture({ decisions: [], dealtWith: { decisions: [], boards: [], reviews: [] }, mergedDeliveries: [LAMP_STEPS] }));
    const ticks = Array.from(list.querySelectorAll<HTMLInputElement>('.sr-entry__tick'));

    expect(texts(list, '.sr-entry__title')).toEqual(['Fit the lamp']);
    expect(texts(list, '.sr-entry__sub')).toEqual(['2 steps · 0 of 2 done · harness']);
    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['steps']);
    expect(list.querySelector('.sr-box')).toBeNull();
    expect(ticks.map((tick) => [tick.disabled, tick.indeterminate])).toEqual([[false, false]]);

    ticks[0].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/steps%3Afit-lamp/tick').flush("Ticked steps:fit-lamp off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('unfolds a box to each step with its own tick, then the ticket, request, board and report chips of its task, and ticks one step alone', async () => {
    fixture.componentRef.setInput('links', { 'fit-lamp': LAMP_LINKS });
    const list = await listed(sitrepFixture({ decisions: [], dealtWith: { decisions: [], boards: [], reviews: [] }, mergedDeliveries: [LAMP_STEPS] }));

    await toggle(list, 'steps:fit-lamp');

    expect(texts(list, '.sr-box__no')).toEqual(['1', '2']);
    expect(texts(list, '.sr-box__text')).toEqual(['Run edi up.', 'Restart the gateway.']);
    expect(texts(list, '.sr-entry__body > .sr-box + app-link-chips .sr-chip')).toEqual(['EDI-31', '#13 · merged', 'board', 'report']);

    list.querySelectorAll<HTMLInputElement>('.sr-box__tick')[1].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/step%3Afit-lamp%3A2/tick').flush("Ticked step:fit-lamp:2 off the captain's list.\n");

    expect(settled).toBe(1);
  });

  it('shows a partly ticked box with its tick half set, its done steps struck through and no tick left on them', async () => {
    const partly = { ...LAMP_STEPS, steps: [{ ...LAMP_STEPS.steps[0], done: true }, LAMP_STEPS.steps[1]] };
    const list = await listed(sitrepFixture({ decisions: [], dealtWith: { decisions: [], boards: [], reviews: [] }, mergedDeliveries: [partly] }));

    await toggle(list, 'steps:fit-lamp');
    const stepTicks = Array.from(list.querySelectorAll<HTMLInputElement>('.sr-box__tick'));

    expect(list.querySelector<HTMLInputElement>('.sr-entry__line > .sr-entry__tick')!.indeterminate).toBe(true);
    expect(texts(list, '.sr-entry__sub')).toEqual(['2 steps · 1 of 2 done · harness']);
    expect(texts(list, '.sr-box__step--done .sr-box__text')).toEqual(['Run edi up.']);
    expect(stepTicks.map((tick) => [tick.checked, tick.disabled])).toEqual([[true, true], [false, false]]);
  });

  it('says why a tick did not land', async () => {
    const list = await listed(everything());

    list.querySelectorAll<HTMLInputElement>('.sr-entry__tick')[6].click();
    await fixture.whenStable();
    http.expectOne('/api/calls/D57/tick').flush('D57 still waits on the captain.\n', { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();

    expect(text(list, '.sr-list__refusal')).toBe('D57 still waits on the captain.');
    expect(settled).toBe(0);
  });

  it('lists an answered round, an ended board and a merged request as dealt with until the captain ticks them', async () => {
    const list = await listed(
      sitrepFixture({
        decisions: [],
        dealtWith: {
          decisions: [],
          boards: [
            { call: 'board:2', task: 'bell-research', title: 'Research the bell', projects: ['harness'], link: null, state: 'round answered' },
            { call: 'board:3', task: 'lamp-research', title: 'Research the lamp', projects: ['harness'], link: null, state: 'the board ended' },
          ],
          reviews: [{ ...REVIEW_WITH_STEPS, call: 'review:fit-lamp', state: 'merged' }],
        },
      }),
    );

    expect(texts(list, '.sr-entry__sub')).toEqual(['round answered · harness', 'the board ended · harness', 'merged · harness']);
    expect(texts(list, '.sr-entry__line > .sr-badge')).toEqual(['answered', 'ended', 'merged']);
    expect(list.querySelectorAll('.sr-entry--dealt')).toHaveLength(3);

    await toggle(list, 'review:fit-lamp');

    expect(texts(list, '.sr-entry__steps li')).toEqual(['Run edi up.', 'Restart the desktop core.']);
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
