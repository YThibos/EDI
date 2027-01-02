import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';

import { Attention } from './attention';
import { listMeasuredOnTheEighthOfDecember, quietTicket, ticketOfSevenSlicesInTwoProjects, withStepDone } from './merged-deliveries.fixture';
import { Ask, DecisionCard, Sitrep, Ticket } from './sitrep';
import { sitrepFixture } from './sitrep.fixture';

const BULB: DecisionCard = {
  number: 'D59',
  task: 'bulb-choice',
  projects: ['harness'],
  title: 'Which bulb?',
  context: '',
  options: [{ key: 'A', text: 'The warm one' }],
  recommended: { key: 'A', why: 'it is enough' },
  urgent: false,
  raisedAt: '2026-10-15T06:10:00Z',
  stops: null,
};

class StubNotification {
  static permission: NotificationPermission = 'granted';
  static shown: { title: string; body?: string }[] = [];
  static requests = 0;

  constructor(title: string, options?: NotificationOptions) {
    StubNotification.shown.push({ title, body: options?.body });
  }

  static requestPermission(): Promise<NotificationPermission> {
    StubNotification.requests++;
    return Promise.resolve('granted');
  }
}

describe('Attention', () => {
  let attention: Attention;
  let title: Title;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', title: 'SITREP · EDI', children: [] },
          { path: 'fleet', title: 'FLEET · EDI', children: [] },
        ]),
      ],
    });
    await TestBed.inject(Router).navigateByUrl('/');
    StubNotification.permission = 'granted';
    StubNotification.shown = [];
    StubNotification.requests = 0;
    vi.stubGlobal('Notification', StubNotification);
    localStorage.clear();
    attention = TestBed.inject(Attention);
    title = TestBed.inject(Title);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('counts what waits on the captain in the tab title, and drops the count once nothing waits', () => {
    attention.follow(sitrepFixture(), 2);
    const counted = title.getTitle();
    attention.follow(sitrepFixture({ decisions: [] }), 0);

    expect(counted).toBe('(2) SITREP · EDI');
    expect(title.getTitle()).toBe('SITREP · EDI');
  });

  it('counts onto the title of the view on screen', async () => {
    await TestBed.inject(Router).navigateByUrl('/fleet');
    attention.follow(sitrepFixture(), 1);

    expect(title.getTitle()).toBe('(1) FLEET · EDI');
  });

  it('announces a new decision or review once, never what the page already showed when it opened', () => {
    const opened = sitrepFixture();
    attention.follow(opened, 1);
    const withMore: Sitrep = sitrepFixture({
      decisions: [...opened.decisions, BULB],
      reviews: [{ task: 'paint-buoy', title: 'Paint the buoy', projects: [], url: 'https://github.com/example-owner/harness/pull/14', afterLanding: { steps: [], landingOrder: null }, stoppedOnAnErrorAt: null }],
    });
    attention.follow(withMore, 3);
    attention.follow(withMore, 3);

    expect(StubNotification.shown).toEqual([
      { title: 'EDI', body: 'I need your decision on D59: Which bulb?' },
      { title: 'EDI', body: 'I have Paint the buoy ready for your review.' },
    ]);
    expect(title.getTitle()).toBe('(3) SITREP · EDI');
  });

  it('announces a new merged delivery once as one box, never once per step nor again as its steps are ticked', () => {
    const opened = sitrepFixture();
    attention.follow(opened, 1);
    const merged = listMeasuredOnTheEighthOfDecember().mergedDeliveries[0];
    const withTheBox: Sitrep = { ...opened, mergedDeliveries: [merged] };
    attention.follow(withTheBox, 2);
    attention.follow(withStepDone(withTheBox, 'step:light-the-harbour:1'), 2);

    expect(StubNotification.shown).toEqual([{ title: 'EDI', body: 'Yours after the merge of HRB-12 Light the harbour from one switch: 16 steps wait on you.' }]);
  });

  it('announces a ticket box once, again only when a merge brings it more steps, and never its quiet line', () => {
    const opened = sitrepFixture();
    const ticket = ticketOfSevenSlicesInTwoProjects();
    attention.follow(opened, 1);
    attention.follow({ ...opened, quietTickets: [quietTicket(ticket)] }, 1);
    attention.follow({ ...opened, tickets: [ticket] }, 2);
    attention.follow(withStepDone({ ...opened, tickets: [ticket] }, 'step:o1-quay:1'), 2);
    attention.follow({ ...opened, tickets: [{ ...ticket, steps: [...ticket.steps, { ...ticket.steps[0], call: 'step:j7-pier:1', task: 'j7-pier' }] }] }, 2);

    expect(StubNotification.shown).toEqual([
      { title: 'EDI', body: 'Yours after the merges of HRB-36: 22 steps wait on you.' },
      { title: 'EDI', body: 'Yours after the merges of HRB-36: 23 steps wait on you.' },
    ]);
  });

  it('announces an ask for his word once, and never one he put off', () => {
    const opened = sitrepFixture();
    const look = listMeasuredOnTheEighthOfDecember().mergedDeliveries[0].steps[0];
    const ask: Ask = { title: 'Keep the tide files', projects: [], step: { ...look, text: 'Make the folder.' }, where: [], undo: [], answer: null, notes: [] };
    attention.follow(opened, 1);
    attention.follow({ ...opened, asks: [ask] }, 2);
    attention.follow({ ...opened, asksPutOff: [{ ...ask, answer: 'not-now' }] }, 1);

    expect(StubNotification.shown).toEqual([{ title: 'EDI', body: 'I ask your word after the merge of Keep the tide files: Make the folder.' }]);
  });

  it('does not announce a delivery box again when a slice queued on its key turns it into a ticket box, nor when it turns back', () => {
    const opened = sitrepFixture();
    const fitLamp = listMeasuredOnTheEighthOfDecember().mergedDeliveries[1];
    const asATicket: Ticket = {
      call: 'ticket:HRB-14',
      key: 'HRB-14',
      projects: fitLamp.projects,
      slices: [
        { task: fitLamp.task, name: 'Fit the lamp on the north pier', stillToBeMerged: false, notes: [], proven: [] },
        { task: 'hang-lamp', name: 'Hang the lamp on the north pier', stillToBeMerged: true, notes: [], proven: [] },
      ],
      steps: fitLamp.steps,
    };
    attention.follow(opened, 1);
    attention.follow({ ...opened, mergedDeliveries: [fitLamp] }, 2);
    attention.follow({ ...opened, tickets: [asATicket] }, 2);
    attention.follow({ ...opened, mergedDeliveries: [fitLamp] }, 2);

    expect(StubNotification.shown).toEqual([{ title: 'EDI', body: 'Yours after the merge of HRB-14 Fit the lamp on the north pier: 11 steps wait on you.' }]);
  });

  it('shows nothing without the browser\'s permission and asks for it only once', () => {
    StubNotification.permission = 'default';
    attention.follow(sitrepFixture(), 1);
    attention.follow(sitrepFixture({ decisions: [BULB] }), 1);
    attention.askOnce();
    attention.askOnce();
    TestBed.resetTestingModule();
    TestBed.inject(Attention).askOnce();

    expect(StubNotification.shown).toEqual([]);
    expect(StubNotification.requests).toBe(1);
  });

  it('works without the browser offering notifications at all', () => {
    vi.stubGlobal('Notification', undefined);

    attention.follow(sitrepFixture(), 1);
    attention.follow(sitrepFixture({ decisions: [BULB] }), 1);
    attention.askOnce();

    expect(title.getTitle()).toBe('(1) SITREP · EDI');
  });
});
