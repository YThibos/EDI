import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { EVENT_SOURCES } from '../console/fleet-stream';
import { listMeasuredOnTheEighthOfDecember, quietTicket, ticketOfSevenSlicesInTwoProjects, withStepDone, withoutDelivery } from '../console/merged-deliveries.fixture';
import { personalityFixture } from '../console/personality.fixture';
import { CheckedStep, StandingStill } from '../console/sitrep';
import { ON_YOU, sitrepFixture } from '../console/sitrep.fixture';
import { speechFixture } from '../console/speech.fixture';
import { SitrepPage } from './sitrep-page';

class FakeEventSource {
  onopen: (() => void) | null = null;
  onerror: (() => void) | null = null;
  readonly listeners = new Map<string, () => void>();
  closed = false;

  addEventListener(name: string, listener: () => void): void {
    this.listeners.set(name, listener);
  }

  close(): void {
    this.closed = true;
  }
}

const NO_STEPS = { steps: [], landingOrder: null };

describe('SitrepPage', () => {
  let http: HttpTestingController;
  let source: FakeEventSource;

  beforeEach(() => {
    source = new FakeEventSource();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: EVENT_SOURCES, useValue: () => source }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('shows the fleet in the approved board sections', async () => {
    const page = (await rendered()).nativeElement as HTMLElement;

    expect(texts(page, '.sr-stat__num')).toEqual(['1', '1', '1', '23']);
    expect(page.querySelector('.sr-stat')?.classList).toContain('sr-stat--hot');
    expect(page.querySelector('.sr-clock__sd')?.textContent).toBe('SD 2026.288 · 08:17 CEST');
    expect(page.querySelector('.sr-brand__wm')?.textContent).toBe('EDI');
    expect(text(page, '.sr-needs .sr-sub')).toBe('1 waiting');
    expect(texts(page, '.sr-entry__title')).toEqual(['D58 Which lamp?']);
    expect(texts(page, '.sr-row__title')).toEqual(['EDI-31 Fit the lamp', 'Tune the horn', 'Scrub the deck']);
    expect(page.textContent).toContain('showing 2 of 23');
    expect(page.textContent).toContain('+21 more queued');
  });

  it('shows every time on the page in the machine’s zone that the core names', async () => {
    const page = (await rendered(sitrepFixture({ zone: 'Europe/London' }))).nativeElement as HTMLElement;

    expect(page.querySelector('.sr-clock__sd')?.textContent).toBe('SD 2026.288 · 07:17 BST');
    expect(text(page, '.sr-foot .sr-meta-mono')).toBe('edi-sitrep.v1 · 2026-10-15 07:17 BST');
  });

  it('counts every board as one with the decisions it answers, and every review that waits on the captain beside the decisions', async () => {
    const page = (
      await rendered(
        sitrepFixture({
          boards: [
            {
              number: '3',
              task: 'lamp-research',
              title: 'Research the lamp',
              projects: ['harness'],
              questions: 2,
              link: 'http://127.0.0.1:4387/session/1a2b3c',
              decisions: [{ number: 'D59', title: 'Which bulb?' }],
            },
          ],
          reviews: [{ task: 'fit-lamp', title: 'Fit the lamp', projects: ['harness'], url: 'https://github.com/example-owner/harness/pull/13', afterLanding: NO_STEPS, stoppedOnAnErrorAt: null }],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(texts(page, '.sr-stat__num')[0]).toBe('3');
    expect(text(page, '.sr-needs .sr-sub')).toBe('3 waiting');
    expect(texts(page, '.sr-entry__link')).toEqual(['http://127.0.0.1:4387/session/1a2b3c', 'https://github.com/example-owner/harness/pull/13']);
  });

  it('shows a decision a board answers on that board alone, never again as an entry of its own', async () => {
    const lamp = sitrepFixture().decisions[0];
    const page = (
      await rendered(
        sitrepFixture({
          decisions: [lamp, { ...lamp, number: 'D59', task: 'bulb-choice', title: 'Which bulb?' }],
          boards: [
            {
              number: '4',
              task: 'bulb-research',
              title: 'Research the bulb',
              projects: ['harness'],
              questions: 0,
              link: 'http://127.0.0.1:4387/session/1a2b3c',
              decisions: [{ number: 'D59', title: 'Which bulb?' }],
            },
          ],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(texts(page, '.sr-entry__title')).toEqual(['D58 Which lamp?', 'Research the bulb']);
    expect(texts(page, '.sr-entry__decision .sr-row__key')).toEqual(['D59']);
    expect(text(page, '.sr-needs .sr-sub')).toBe('2 waiting');
  });

  it('shows the captain\'s list in place of the deck, its card counter and the lines beneath it', async () => {
    const page = (await rendered()).nativeElement as HTMLElement;

    expect(page.querySelector('.sr-needs app-captains-list')).not.toBeNull();
    expect(page.querySelector('app-decision-deck')).toBeNull();
    expect(page.querySelector('app-waiting-list')).toBeNull();
    expect(page.textContent).not.toContain('card 1 of');
  });

  it('shrinks the list to a strip that says so once nothing waits, and gives ongoing the room', async () => {
    const page = (await rendered(sitrepFixture({ decisions: [] }))).nativeElement as HTMLElement;
    const columns = page.querySelector<HTMLElement>('.sr-cols')!;

    expect(page.querySelector('.sr-needs')?.classList).toContain('sr-section--strip');
    expect(text(page, '.sr-needs .sr-strip__words')).toBe('Nothing needs you');
    expect(page.querySelector('app-captains-list')).toBeNull();
    expect(columns.style.getPropertyValue('--needs-track')).toBe('52px');
    expect(page.querySelector('.sr-stat')?.classList).toContain('sr-stat--call');
  });

  it('lists a request still changing under At work as coming back to the captain, never under what needs a decision', async () => {
    const page = (
      await rendered(
        sitrepFixture({
          decisions: [],
          atWork: [{ ...sitrepFixture().atWork[0], comingBack: 'pipeline review' }],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(texts(page, '.sr-stat__num')[0]).toBe('0');
    expect(page.querySelector('.sr-needs')?.classList).toContain('sr-section--strip');
    expect(text(page, '.sr-ongoing .sr-row__back')).toBe('changing, back to you when it is ready: pipeline review');
  });

  it('lists a finished scout under Research done with its next step, and a merge that did not land as standing still, never at work', async () => {
    const notLanded = 'its cleanup found work that has not landed: commit b30e15a9f1c2 "Varnish the mast" is not in origin/main';
    const page = (
      await rendered(
        sitrepFixture({
          researchDone: [{ task: 'survey-lamps', key: 'EDI-40', title: 'Survey the lamps', projects: ['harness'], nextStep: 'promote its plan, or retire it', waitsOn: ON_YOU }],
          standingStill: [standingStill({ task: 'paint-mast', title: 'Paint the mast', state: 'not landed', notLanded })],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(texts(page, '.sr-ongoing .sr-sign')).toEqual(['02At work']);
    expect(texts(page, 'app-ongoing-list .sr-row__title')).toEqual(['EDI-31 Fit the lamp']);
    expect(texts(page, '.sr-charted .sr-sign')).toEqual(['03Charted next', 'Research done']);
    expect(texts(page, 'app-research-done-list .sr-row__title')).toEqual(['EDI-40 Survey the lamps']);
    expect(texts(page, 'app-research-done-list .sr-row__sub')).toEqual(['promote its plan, or retire it · harness']);
    expect(texts(page, 'app-research-done-list .sr-waits')).toEqual(['on you']);
    expect(texts(page, 'app-standing-still-list .sr-row__title')).toEqual(['Paint the mast']);
    expect(texts(page, 'app-standing-still-list .sr-badge')).toEqual(['not landed']);
    expect(page.querySelectorAll('app-standing-still-list .sr-badge')[0]?.classList).toContain('sr-badge--danger');
    expect(text(page, 'app-standing-still-list .sr-row__unlanded')).toBe(notLanded);
    expect(texts(page, '.sr-stat__num')[1]).toBe('1');
  });

  it('lists a delivered ship whose request merged into another branch as standing still with its note, not in red', async () => {
    const note = 'its request merged into slice/lamps, so the work did not land through its own request;'
      + ' once slice/lamps lands on the base and its worker is stopped, edi cleanup fit-lamp retires it';
    const page = (await rendered(sitrepFixture({ standingStill: [standingStill({ state: 'delivered', note })] }))).nativeElement as HTMLElement;

    expect(texts(page, 'app-standing-still-list .sr-badge')).toEqual(['delivered']);
    expect(texts(page, 'app-standing-still-list .sr-row__sub')).toEqual(['ship · harness', note]);
    expect(page.querySelector('app-standing-still-list .sr-row__unlanded')).toBeNull();
  });

  it('lists every task waiting on someone outside with whom it waits on, apart from the columns', async () => {
    const page = (
      await rendered(
        sitrepFixture({
          waitingOnOthers: [
            {
              task: 'order-lens',
              key: 'EDI-52',
              title: 'Order the lens',
              kind: 'ship',
              projects: ['harness'],
              slice: 'EDI-50 slice 2',
              why: 'the permit for the new lens',
              waitsOn: { party: 'outside', name: 'the harbour board', since: '2026-10-13T09:00:00Z', stale: false },
            },
          ],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(texts(page, '.sr-band .sr-sign')).toEqual(['Waiting on others']);
    expect(text(page, '.sr-waiting-on-others .sr-sub')).toBe('1');
    expect(texts(page, 'app-waiting-on-others-list .sr-row__title')).toEqual(['EDI-52 Order the lens']);
    expect(text(page, 'app-waiting-on-others-list .sr-row__sub')).toBe('EDI-50 slice 2 · waits on the harbour board for 45 hours: the permit for the new lens · harness');
    expect(text(page, 'app-waiting-on-others-list .sr-waits')).toBe('on the harbour board');
    expect(page.querySelector('app-waiting-on-others-list .sr-waits')?.getAttribute('title')).toBe('Waits on the harbour board since SD 2026.286 · 11:00 CEST');
    expect(page.querySelector('app-waiting-on-others-list .sr-waits')?.classList).toContain('sr-waits--outside');
  });

  it('marks a card that has waited on nobody for longer than a day as stale', async () => {
    const page = (
      await rendered(
        sitrepFixture({
          standingStill: [
            standingStill({ task: 'paint-mast', title: 'Paint the mast', waitsOn: { party: 'nobody', name: null, since: '2026-10-13T06:00:00Z', stale: true } }),
            standingStill({ task: 'tune-horn', title: 'Tune the horn', waitsOn: { party: 'nobody', name: null, since: '2026-10-15T05:00:00Z', stale: false } }),
          ],
        }),
      )
    ).nativeElement as HTMLElement;

    const rows = Array.from(page.querySelectorAll('app-standing-still-list .sr-row'));
    expect(rows.map((row) => texts(row as HTMLElement, '.sr-waits'))).toEqual([['on nobody', 'stale'], ['on nobody']]);
    expect(rows[0].querySelector('.sr-waits--stale')).not.toBeNull();
  });

  it('labels every card with who it waits on: the captain, a worker, someone outside or nobody', async () => {
    const page = (await rendered(sitrepFixture({ standingStill: [standingStill({})] }))).nativeElement as HTMLElement;

    expect(texts(page, '.sr-needs .sr-waits')).toEqual(['on you']);
    expect(texts(page, 'app-ongoing-list .sr-waits')).toEqual(['on a worker']);
    expect(texts(page, 'app-charted-list .sr-waits')).toEqual(['on you', 'on a worker']);
    expect(texts(page, 'app-standing-still-list .sr-waits')).toEqual(['on nobody']);
    expect(page.querySelectorAll('.sr-row').length + page.querySelectorAll('.sr-entry').length).toBe(page.querySelectorAll('app-waits-on').length);
  });

  it('counts in each heading exactly the cards listed under it', async () => {
    const page = (
      await rendered(
        sitrepFixture({
          atWork: [sitrepFixture().atWork[0], { ...sitrepFixture().atWork[0], task: 'oil-gate', key: null, title: 'Oil the gate' }],
          standingStill: [standingStill({}), standingStill({ task: 'tune-horn', title: 'Tune the horn' })],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(text(page, '.sr-ongoing .sr-sub')).toBe(String(page.querySelectorAll('app-ongoing-list .sr-row').length));
    expect(texts(page, '.sr-stat__num')[1]).toBe('2');
    expect(text(page, '.sr-standing-still .sr-sub')).toBe(String(page.querySelectorAll('app-standing-still-list .sr-row').length));
    expect(text(page, '.sr-standing-still .sr-sub')).toBe('2');
  });

  it('shows no band while nothing waits on others or stands still', async () => {
    const page = (await rendered()).nativeElement as HTMLElement;

    expect(texts(page, '.sr-ongoing .sr-sign')).toEqual(['02At work']);
    expect(page.querySelector('.sr-band')).toBeNull();
  });

  it('shows a worker question under its ongoing task as EDI\'s, in the calm tone, never as waiting on the captain', async () => {
    const page = (
      await rendered(
        sitrepFixture({
          decisions: [],
          atWork: [{ ...sitrepFixture().atWork[0], state: 'with me', doing: 'I am settling a question' }],
          workerQuestions: [
            { task: 'fit-lamp', title: 'Fit the lamp', projects: ['harness'], question: 'Which socket does the lamp take?', askedAt: '2026-10-15T06:00:00Z' },
          ],
        }),
      )
    ).nativeElement as HTMLElement;

    expect(text(page, '.sr-ongoing .sr-badge')).toBe('with me');
    expect(page.querySelector('.sr-ongoing .sr-badge')?.classList).toContain('sr-badge--info');
    expect(text(page, '.sr-ongoing .sr-row__asked')).toBe('waiting on me for 17 minutes: Which socket does the lamp take?');
    expect(page.querySelector('.sr-needs')?.classList).toContain('sr-section--strip');
  });

  it('says the fleet stands still on the usage limit until its reset, and drops the notice once work goes on', async () => {
    const fixture = await rendered(
      sitrepFixture({
        usageLimit: { resetsAt: '2026-10-15T16:00:00Z', tasks: ['fit-lamp'] },
        atWork: [],
        standingStill: [
          standingStill({
            task: 'fit-lamp',
            key: 'EDI-31',
            title: 'Fit the lamp',
            projects: ['harness', 'garden'],
            state: 'usage limit',
            doing: 'stopped on the session limit',
            limitResetsAt: '2026-10-15T16:00:00Z',
          }),
        ],
      }),
    );
    const page = fixture.nativeElement as HTMLElement;

    expect(text(page, '.sr-limit-stop')).toBe('The fleet stands still on the usage limit until 18:00 CEST: 1 worker waits for the reset, and I resume it then.');
    expect(page.querySelector('.sr-limit-stop + .sr-glance')).not.toBeNull();
    expect(text(page, '.sr-standing-still .sr-row__sub')).toBe('stopped on the session limit until 18:00 CEST · ship · harness + garden');

    source.listeners.get('fleet')?.();
    http.expectOne('/api/sitrep').flush(sitrepFixture());
    await fixture.whenStable();

    expect(page.querySelector('.sr-limit-stop')).toBeNull();
  });

  it('puts what needs a decision, what is ongoing and what is charted next side by side, in that order, with a border between each two', async () => {
    const page = (await rendered()).nativeElement as HTMLElement;

    expect(texts(page, '.sr-cols > .sr-section .sr-sign')).toEqual(['01Needs your decision', '02At work', '03Charted next']);
    expect(Array.from(page.querySelectorAll('.sr-cols > *')).map((child) => child.tagName.toLowerCase())).toEqual([
      'section',
      'app-column-border',
      'section',
      'app-column-border',
      'section',
      'router-outlet',
    ]);
  });

  it('moves what landed recently off the sitrep to its own tab, with its count', async () => {
    const page = (await rendered()).nativeElement as HTMLElement;

    expect(page.querySelector('app-landed-list')).toBeNull();
    expect(page.textContent).not.toContain('Recently landed');
    expect(texts(page, '.sr-view')).toEqual(['Sitrep1', 'Fleet', 'Week', 'Landed1', 'Bridge']);
  });

  it('starts what is charted next at about two thirds of its former width and folds it into a strip that shows its count', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;
    const columns = page.querySelector<HTMLElement>('.sr-cols')!;

    expect(columns.style.getPropertyValue('--charted-track')).toBe('minmax(0, 21.0%)');
    expect(columns.style.getPropertyValue('--needs-track')).toBe('minmax(0, 36.0%)');

    page.querySelector<HTMLButtonElement>('.sr-fold')!.click();
    await fixture.whenStable();

    expect(columns.style.getPropertyValue('--charted-track')).toBe('52px');
    expect(text(page, '.sr-charted .sr-strip__count')).toBe('23');
    expect(page.querySelector('app-charted-list')).toBeNull();
    expect(JSON.parse(localStorage.getItem('edi.console.sitrep-columns') ?? '{}').chartedFolded).toBe(true);
  });

  it('resizes the blocks by dragging the border between two, remembers the widths and restores the default on a double click', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;
    const columns = page.querySelector<HTMLElement>('.sr-cols')!;
    columns.getBoundingClientRect = () => ({ width: 1000 }) as DOMRect;
    const border = page.querySelector<HTMLElement>('app-column-border')!;

    border.dispatchEvent(new PointerEvent('pointerdown', { pointerId: 1, button: 0, clientX: 400 }));
    border.dispatchEvent(new PointerEvent('pointermove', { pointerId: 1, clientX: 500 }));
    border.dispatchEvent(new PointerEvent('pointerup', { pointerId: 1, clientX: 500 }));
    await fixture.whenStable();

    expect(columns.style.getPropertyValue('--needs-track')).toBe('minmax(0, 46.0%)');
    expect(JSON.parse(localStorage.getItem('edi.console.sitrep-columns') ?? '{}').needs).toBeCloseTo(0.46);

    const again = (await rendered()).nativeElement as HTMLElement;
    expect(again.querySelector<HTMLElement>('.sr-cols')!.style.getPropertyValue('--needs-track')).toBe('minmax(0, 46.0%)');

    border.dispatchEvent(new MouseEvent('dblclick'));
    await fixture.whenStable();

    expect(columns.style.getPropertyValue('--needs-track')).toBe('minmax(0, 36.0%)');
  });

  it('renders with the default widths when the browser keeps nothing', async () => {
    const reading = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('storage is off');
    });
    const writing = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('storage is off');
    });
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;

    page.querySelector<HTMLButtonElement>('.sr-fold')!.click();
    await fixture.whenStable();

    expect(page.querySelector<HTMLElement>('.sr-cols')!.style.getPropertyValue('--needs-track')).toBe('minmax(0, 36.0%)');
    expect(text(page, '.sr-charted .sr-strip__count')).toBe('23');
    reading.mockRestore();
    writing.mockRestore();
  });

  it('reads the sitrep again whenever the fleet changes', async () => {
    const fixture = await rendered();

    source.listeners.get('fleet')?.();
    http.expectOne('/api/sitrep').flush(sitrepFixture({ decisions: [] }));
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('.sr-needs')?.classList).toContain('sr-section--strip');
    expect(text(fixture.nativeElement, '.sr-foot .sr-meta-mono:last-child')).toBe('live · answers go straight to me');
  });

  it('shows the presence and asks EDI for present or a demo from the header', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;

    expect(text(page, '.sr-presence__mode')).toBe('quiet');
    expect(page.querySelector('.sr-presence__mode')?.getAttribute('title')).toContain('after a stretch without a typed message');
    expect(texts(page, '.sr-presence__button')).toEqual(['Present', 'Demo', 'Away']);

    (page.querySelectorAll('.sr-presence__button')[1] as HTMLButtonElement).click();
    const chosen = http.expectOne('/api/presence');
    expect(chosen.request.body).toEqual({ mode: 'demo' });
    expect(chosen.request.headers.get('X-EDI-Console')).toBe('1');
    chosen.flush('Presence: present for a demo until 2026-10-15 11:00 CEST.');
    http.expectOne('/api/sitrep').flush(sitrepFixture({ presence: { mode: 'present', demo: true, words: 'present for a demo until 2026-10-15 11:00 CEST' } }));
    await fixture.whenStable();

    expect(text(page, '.sr-presence__mode')).toBe('demo');
    expect(texts(page, '.sr-presence__button')).toEqual(['End demo']);
  });

  it('sets quiet from the header while present', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;
    http.expectNone('/api/presence');
    source.listeners.get('fleet')?.();
    http.expectOne('/api/sitrep').flush(sitrepFixture({ presence: { mode: 'present', demo: false, words: 'present' } }));
    await fixture.whenStable();

    expect(texts(page, '.sr-presence__button')).toEqual(['Demo', 'Quiet', 'Away']);
    (page.querySelectorAll('.sr-presence__button')[1] as HTMLButtonElement).click();

    expect(http.expectOne('/api/presence').request.body).toEqual({ mode: 'quiet' });
  });

  it('goes away from the header only with the captain\'s own words as its mandate', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;
    const away = Array.from(page.querySelectorAll<HTMLButtonElement>('.sr-presence__button')).find((button) => button.textContent?.trim() === 'Away');

    away?.click();
    await fixture.whenStable();
    const goAway = Array.from(page.querySelectorAll<HTMLButtonElement>('.sr-away button')).find((button) => button.textContent?.trim() === 'Go away');
    expect(goAway?.disabled).toBe(true);
    const words = page.querySelector('.sr-away__words') as HTMLInputElement;
    words.value = '  Carry on with the lamp; start nothing new.  ';
    words.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(goAway?.disabled).toBe(false);
    goAway?.click();

    const chosen = http.expectOne('/api/presence');
    expect(chosen.request.body).toEqual({ mode: 'away', mandate: 'Carry on with the lamp; start nothing new.' });
    chosen.flush('Presence: away since 2026-10-15 08:20 CEST.');
    http.expectOne('/api/sitrep').flush(sitrepFixture({ presence: { mode: 'away', demo: false, words: 'away since 2026-10-15 08:20 CEST' } }));
    await fixture.whenStable();

    expect(page.querySelector('.sr-away')).toBeNull();
    expect(texts(page, '.sr-presence__button')).toEqual(['Present', 'Demo', 'Quiet']);
  });

  it('puts the links of each row under it, by its task', async () => {
    const fixture = TestBed.createComponent(SitrepPage);
    http.expectOne('/api/captains-look').flush('Recorded that the captain looked at the page.\n');
    http.expectOne('/api/sitrep').flush(
      sitrepFixture({
        links: {
          'fit-lamp': { key: 'EDI-31', tracker: null, request: null, branch: { name: 'feature/EDI-31', url: 'https://github.com/example-owner/harness/tree/feature/EDI-31' },
            board: null, report: null, decisions: [], filesAsLanded: null },
        },
      }),
    );
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    expect(texts(page, 'app-ongoing-list .sr-chip')).toEqual(['feature/EDI-31']);
  });

  it('opens one settings panel from the header, the personality first and speech second, and closes it again', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;
    const latch = page.querySelector('.sr-latch') as HTMLButtonElement;

    expect(latch.textContent?.trim()).toBe('Settings');
    expect(page.querySelector('app-settings-panel')).toBeNull();
    expect(latch.getAttribute('aria-expanded')).toBe('false');

    await openTheSettings(fixture);

    expect(latch.getAttribute('aria-expanded')).toBe('true');
    expect(page.querySelector('.sr-main > app-settings-panel + .sr-glance')).not.toBeNull();
    expect(page.querySelectorAll('app-settings-panel')).toHaveLength(1);
    expect(texts(page, 'app-settings-panel .sr-sign')).toEqual(['Personality', 'Speech']);
    expect(page.querySelectorAll('app-personality-desk .sr-slider')).toHaveLength(9);
    expect(page.querySelectorAll('app-speech-desk .sr-slider')).toHaveLength(4);

    (Array.from(page.querySelectorAll('app-speech-desk button')).find((button) => button.textContent?.trim() === 'Close') as HTMLButtonElement).click();
    await fixture.whenStable();

    expect(page.querySelector('app-settings-panel')).toBeNull();
    expect(latch.getAttribute('aria-expanded')).toBe('false');

    await openTheSettings(fixture);
    (Array.from(page.querySelectorAll('app-personality-desk button')).find((button) => button.textContent?.trim() === 'Close') as HTMLButtonElement).click();
    await fixture.whenStable();

    expect(page.querySelector('app-settings-panel')).toBeNull();
  });

  it('tells the open personality part a demo holds once the header has asked EDI for one', async () => {
    const fixture = await rendered();
    const page = fixture.nativeElement as HTMLElement;

    await openTheSettings(fixture);

    expect(page.textContent).not.toContain('While the demo holds');

    (page.querySelectorAll('.sr-presence__button')[1] as HTMLButtonElement).click();
    http.expectOne('/api/presence').flush('Presence: present for a demo until 2026-10-15 11:00 CEST.');
    http.expectOne('/api/sitrep').flush(sitrepFixture({ presence: { mode: 'present', demo: true, words: 'present for a demo until 2026-10-15 11:00 CEST' } }));
    await fixture.whenStable();

    expect(text(page, 'app-personality-desk .sr-desk__foot')).toContain("While the demo holds, I speak with the demo's levels on top of these.");
  });

  async function openTheSettings(fixture: ComponentFixture<SitrepPage>): Promise<void> {
    (fixture.nativeElement.querySelector('.sr-latch') as HTMLButtonElement).click();
    await fixture.whenStable();
    http.expectOne('/api/personality').flush(personalityFixture());
    http.expectOne('/api/speech').flush(speechFixture());
    await fixture.whenStable();
  }

  it('tells the core the captain looked when the page opens and when its window regains focus', async () => {
    const fixture = TestBed.createComponent(SitrepPage);
    const opened = http.expectOne('/api/captains-look');
    opened.flush('Recorded that the captain looked at the page.\n');
    http.expectOne('/api/sitrep').flush(sitrepFixture());
    await fixture.whenStable();

    window.dispatchEvent(new Event('focus'));

    expect(opened.request.method).toBe('POST');
    http.expectOne('/api/captains-look').flush('Recorded that the captain looked at the page.\n');
    http.expectOne('/api/sitrep').flush(sitrepFixture());
  });

  it('asks the captain to sign in when the console has no session', async () => {
    const fixture = TestBed.createComponent(SitrepPage);
    http.expectOne('/api/captains-look').flush('Recorded that the captain looked at the page.\n');
    http.expectOne('/api/sitrep').flush('This call needs a console session.', { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();

    expect(text(fixture.nativeElement, '.sr-notice__title')).toBe('Sign in to see the sitrep');
  });

  describe('on the list measured on 8 December 2026, 3 boards and 50 steps from 13 deliveries', () => {
    const measured = listMeasuredOnTheEighthOfDecember();
    const lampStepOneDone = withStepDone(measured, 'step:fit-lamp:1');

    it('shows one folded box per merged delivery and counts the boxes, with the steps open beside them', async () => {
      const page = (await rendered(measured)).nativeElement as HTMLElement;

      expect(page.querySelectorAll('.sr-entry')).toHaveLength(16);
      expect(boxes(page)).toHaveLength(13);
      expect(text(page, '.sr-needs .sr-sub')).toBe('16 waiting · 50 steps open');
      expect(texts(page, '.sr-stat__num')[0]).toBe('16');
      expect(text(page, '.sr-view__count')).toBe('16');
      expect(page.querySelectorAll('.sr-box')).toHaveLength(0);
      expect(texts(box(page, 'steps:light-the-harbour'), '.sr-entry__sub')).toEqual(['1 test · 15 to-dos · 0 of 16 done · lighthouse']);
      expect(box(page, 'steps:light-the-harbour').querySelectorAll('.sr-marks__mark')).toHaveLength(16);
    });

    it('opens a box by its title or its chevron, one entry at a time, and changes no count by folding', async () => {
      const fixture = await rendered(measured);
      const page = fixture.nativeElement as HTMLElement;

      box(page, 'steps:fit-lamp').querySelector<HTMLButtonElement>('.sr-entry__name')!.click();
      await fixture.whenStable();

      expect(texts(page, '.sr-entry--open .sr-entry__title')).toEqual(['HRB-14 Fit the lamp on the north pier']);
      expect(page.querySelectorAll('.sr-entry--open .sr-box__step')).toHaveLength(11);
      expect(page.querySelectorAll('.sr-entry--open .sr-box__tick:not(:disabled)')).toHaveLength(11);
      expect(text(page, '.sr-needs .sr-sub')).toBe('16 waiting · 50 steps open');

      box(page, 'steps:paint-buoy').querySelector<HTMLButtonElement>('.sr-entry__toggle')!.click();
      await fixture.whenStable();

      expect(texts(page, '.sr-entry--open .sr-entry__title')).toEqual(['HRB-15 Paint the buoys in the shipping colours']);
      expect(page.querySelectorAll('.sr-entry--open .sr-box__step')).toHaveLength(5);
      expect(text(page, '.sr-needs .sr-sub')).toBe('16 waiting · 50 steps open');
      expect(texts(page, '.sr-stat__num')[0]).toBe('16');
    });

    it('closes one step with its own tick, half sets the box\'s tick and keeps the done step visible, struck through', async () => {
      const fixture = await rendered(measured);
      const page = fixture.nativeElement as HTMLElement;
      box(page, 'steps:fit-lamp').querySelector<HTMLButtonElement>('.sr-entry__name')!.click();
      await fixture.whenStable();

      stepTick(page, 'step:fit-lamp:1').click();
      http.expectOne('/api/calls/step%3Afit-lamp%3A1/tick').flush("Ticked step:fit-lamp:1 off the captain's list.\n");
      http.expectOne('/api/sitrep').flush(lampStepOneDone);
      await fixture.whenStable();

      const lamp = box(page, 'steps:fit-lamp');
      expect(boxTick(lamp).indeterminate).toBe(true);
      expect(boxTick(lamp).checked).toBe(false);
      expect(texts(lamp, '.sr-entry__sub')).toEqual(['1 test · 10 to-dos · 1 of 11 done · harness']);
      expect(lamp.querySelectorAll('.sr-marks__mark--done')).toHaveLength(1);
      expect(texts(lamp, '.sr-box__step--done .sr-box__text')).toEqual(['Check part 1 of fit-lamp on the test harbour.']);
      expect(stepTick(page, 'step:fit-lamp:1').checked).toBe(true);
      expect(stepTick(page, 'step:fit-lamp:1').disabled).toBe(true);
      expect(boxTick(box(page, 'steps:paint-buoy')).indeterminate).toBe(false);
      expect(text(page, '.sr-needs .sr-sub')).toBe('16 waiting · 49 steps open');
      expect(texts(page, '.sr-stat__num')[0]).toBe('16');
    });

    it('closes every open step of a box with its one tick, and the box leaves the list and the counts', async () => {
      const fixture = await rendered(lampStepOneDone);
      const page = fixture.nativeElement as HTMLElement;

      boxTick(box(page, 'steps:fit-lamp')).click();
      http.expectOne('/api/calls/steps%3Afit-lamp/tick').flush("Ticked steps:fit-lamp off the captain's list.\n");
      http.expectOne('/api/sitrep').flush(withoutDelivery(lampStepOneDone, 'steps:fit-lamp'));
      await fixture.whenStable();

      expect(boxes(page)).toHaveLength(12);
      expect(page.querySelector('.sr-entry__toggle[aria-label$=" steps:fit-lamp"]')).toBeNull();
      expect(text(page, '.sr-needs .sr-sub')).toBe('15 waiting · 39 steps open');
      expect(texts(page, '.sr-stat__num')[0]).toBe('15');
      expect(text(page, '.sr-view__count')).toBe('15');
    });
  });

  describe('with an update worth it', () => {
    const update = { headline: 'An update is worth it: 2 changes wait', titles: ['Fit the lantern', 'Paint the buoy'] };

    it('shows one folded line above the lists that unfolds to the titles of what it brings', async () => {
      const page = (await rendered(sitrepFixture({ update }))).nativeElement as HTMLElement;

      expect(text(page, '.sr-update__headline')).toBe('An update is worth it: 2 changes wait');
      expect(page.querySelector<HTMLDetailsElement>('.sr-update')!.open).toBe(false);
      expect(texts(page, '.sr-update__change')).toEqual(['Fit the lantern', 'Paint the buoy']);
    });

    it('has no tick, and counts in no number of what waits', async () => {
      const page = (await rendered(sitrepFixture({ decisions: [], update }))).nativeElement as HTMLElement;

      expect(page.querySelector('.sr-update button, .sr-update input')).toBeNull();
      expect(text(page, '.sr-strip--clear .sr-strip__words')).toBe('Nothing needs you');
      expect(texts(page, '.sr-stat__num')[0]).toBe('0');
    });

    it('is no line at all once the installed build holds the changes', async () => {
      const page = (await rendered()).nativeElement as HTMLElement;

      expect(page.querySelector('.sr-update')).toBeNull();
    });
  });

  describe('with a ticket of seven slices in two projects beside two deliveries and three boards', () => {
    const measured = listMeasuredOnTheEighthOfDecember();
    const ticket = ticketOfSevenSlicesInTwoProjects();
    const withTheTicket = { ...measured, mergedDeliveries: measured.mergedDeliveries.slice(0, 2), tickets: [ticket] };

    it('counts the ticket box as one in "need you" and in "n waiting", whatever the number of its slices', async () => {
      const page = (await rendered(withTheTicket)).nativeElement as HTMLElement;

      expect(text(page, '.sr-needs .sr-sub')).toBe('6 waiting · 49 steps open');
      expect(texts(page, '.sr-stat__num')[0]).toBe('6');
      expect(text(page, '.sr-view__count')).toBe('6');
    });

    it('moves the ticket to a quiet line its tick leaves uncounted, while a slice is still to merge', async () => {
      const fixture = await rendered(withTheTicket);
      const page = fixture.nativeElement as HTMLElement;

      boxTick(box(page, 'ticket:HRB-36')).click();
      http.expectOne('/api/calls/ticket%3AHRB-36/tick').flush("Ticked ticket:HRB-36 off the captain's list.\n");
      http.expectOne('/api/sitrep').flush({ ...withTheTicket, tickets: [], quietTickets: [quietTicket(ticket)] });
      await fixture.whenStable();

      expect(text(page, '.sr-needs .sr-sub')).toBe('5 waiting · 27 steps open');
      expect(texts(page, '.sr-stat__num')[0]).toBe('5');
      expect(text(page, '.sr-view__count')).toBe('5');
      expect(texts(page, '.sr-entry--quiet .sr-entry__title .sr-row__key')).toEqual(['HRB-36']);
      expect(page.querySelector('.sr-entry:last-child')!.classList).toContain('sr-entry--quiet');
    });
  });

  describe('with a step I checked for the captain', () => {
    const checked: CheckedStep = {
      title: 'Fit the lamp',
      projects: ['harness'],
      step: {
        call: 'step:fit-lamp:1',
        task: 'fit-lamp',
        number: 1,
        kind: 'do',
        reason: null,
        text: 'Read the health of the gateway.',
        pieces: [{ kind: 'text', text: 'Read the health of the gateway.', href: null, anchor: null, address: null }],
        checklist: [],
        done: true,
        check: { outcome: 'passed', command: 'gateway health', answer: 'it runs', because: null, at: '2026-10-15T05:30:00Z' },
        factUnreadable: null,
        waitsSince: null,
      },
    };
    const nothingWaits = sitrepFixture({ decisions: [], checkedForYouTotal: 1 });

    async function unfolded(): Promise<ComponentFixture<SitrepPage>> {
      const fixture = await rendered(nothingWaits);
      const section = (fixture.nativeElement as HTMLElement).querySelector<HTMLDetailsElement>('.sr-checked')!;
      section.open = true;
      section.dispatchEvent(new Event('toggle'));
      await fixture.whenStable();
      http.expectOne('/api/checked-for-you').flush([checked]);
      await fixture.whenStable();
      return fixture;
    }

    it('folds it under "Checked for you", in no count, also when nothing waits, and reads its evidence only once unfolded', async () => {
      const page = (await rendered(nothingWaits)).nativeElement as HTMLElement;

      expect(text(page, '.sr-strip--clear .sr-strip__words')).toBe('Nothing needs you');
      expect(texts(page, '.sr-stat__num')[0]).toBe('0');
      expect(page.querySelector<HTMLDetailsElement>('.sr-checked')!.open).toBe(false);
      expect(text(page, '.sr-checked__summary .sr-sign')).toBe('Checked for you');
      expect(text(page, '.sr-checked__summary .sr-sub')).toBe('1 step, nothing to tick');
      http.expectNone('/api/checked-for-you');
    });

    it('shows each with its evidence and its time once unfolded', async () => {
      const page = (await unfolded()).nativeElement as HTMLElement;

      expect(texts(page, '.sr-checked__text')).toEqual(['Read the health of the gateway.']);
      expect(texts(page, '.sr-checked__from')).toEqual(['Fit the lamp · step 1 · harness']);
      expect(texts(page, '.sr-evidence__outcome')).toEqual(['I ran it and it passed · 07:30 CEST']);
      expect(texts(page, '.sr-evidence__command')).toEqual(['gateway health']);
      expect(texts(page, '.sr-evidence__answer')).toEqual(['it runs']);
    });

    it('shows no such section when I checked nothing', async () => {
      const page = (await rendered()).nativeElement as HTMLElement;

      expect(page.querySelector('.sr-checked')).toBeNull();
    });

    it('puts it back on the list as the captain\'s and reads the page again', async () => {
      const fixture = await unfolded();
      const page = fixture.nativeElement as HTMLElement;

      page.querySelector<HTMLButtonElement>('.sr-checked__back')!.click();
      const request = http.expectOne('/api/calls/step%3Afit-lamp%3A1/put-back');
      expect(request.request.headers.get('X-EDI-Console')).toBe('1');
      request.flush("step:fit-lamp:1 is back on the captain's list.\n");
      http.expectOne('/api/sitrep').flush(sitrepFixture({ decisions: [] }));
      await fixture.whenStable();

      expect(page.querySelector('.sr-checked')).toBeNull();
    });

    it('reads what was checked again when the page is read again while unfolded', async () => {
      const fixture = await unfolded();
      const page = fixture.nativeElement as HTMLElement;

      page.querySelector<HTMLButtonElement>('.sr-checked__back')!.click();
      http.expectOne('/api/calls/step%3Afit-lamp%3A1/put-back').flush('Back.\n');
      http.expectOne('/api/sitrep').flush({ ...nothingWaits, generated: '2026-10-15T06:20:00Z' });
      await fixture.whenStable();
      http.expectOne('/api/checked-for-you').flush([{ ...checked, title: 'Hang the bell' }]);
      await fixture.whenStable();

      expect(texts(page, '.sr-checked__from')).toEqual(['Hang the bell · step 1 · harness']);
    });

    it('says why it could not read what was checked', async () => {
      const fixture = await rendered(nothingWaits);
      const page = fixture.nativeElement as HTMLElement;
      const section = page.querySelector<HTMLDetailsElement>('.sr-checked')!;
      section.open = true;
      section.dispatchEvent(new Event('toggle'));
      await fixture.whenStable();
      http.expectOne('/api/checked-for-you').flush('The core is stopping.', { status: 503, statusText: 'Unavailable' });
      await fixture.whenStable();

      expect(text(page, '.sr-checked__refusal')).toBe('The core is stopping.');
    });

    it('says why it could not be put back', async () => {
      const fixture = await unfolded();
      const page = fixture.nativeElement as HTMLElement;

      page.querySelector<HTMLButtonElement>('.sr-checked__back')!.click();
      http.expectOne('/api/calls/step%3Afit-lamp%3A1/put-back').flush('There is nothing to put back.\n', { status: 409, statusText: 'Conflict' });
      await fixture.whenStable();

      expect(text(page, '.sr-checked__refusal')).toBe('There is nothing to put back.');
      expect(page.querySelector<HTMLButtonElement>('.sr-checked__back')!.disabled).toBe(false);
    });
  });

  async function rendered(sitrep = sitrepFixture()): Promise<ComponentFixture<SitrepPage>> {
    const fixture = TestBed.createComponent(SitrepPage);
    http.expectOne('/api/captains-look').flush('Recorded that the captain looked at the page.\n');
    http.expectOne('/api/sitrep').flush(sitrep);
    await fixture.whenStable();
    return fixture;
  }
});

function text(page: HTMLElement, selector: string): string {
  return page.querySelector(selector)?.textContent?.trim() ?? '';
}

function texts(page: HTMLElement, selector: string): string[] {
  return Array.from(page.querySelectorAll(selector)).map((element) => element.textContent?.replace(/\s+/g, ' ').trim() ?? '');
}

function boxes(page: HTMLElement): HTMLElement[] {
  return Array.from(page.querySelectorAll<HTMLElement>('.sr-entry')).filter((entry) => entry.querySelector('.sr-entry__toggle[aria-label*=" steps:"]'));
}

function box(page: HTMLElement, call: string): HTMLElement {
  return page.querySelector<HTMLElement>(`.sr-entry__toggle[aria-label$=" ${call}"]`)!.closest<HTMLElement>('.sr-entry')!;
}

function boxTick(box: HTMLElement): HTMLInputElement {
  return box.querySelector<HTMLInputElement>('.sr-entry__line > .sr-entry__tick')!;
}

function stepTick(page: HTMLElement, call: string): HTMLInputElement {
  return page.querySelector<HTMLInputElement>(`.sr-box__tick[aria-label*="${call} "]`)!;
}

function standingStill(changes: Partial<StandingStill>): StandingStill {
  return {
    task: 'fit-lamp',
    key: null,
    title: 'Fit the lamp',
    kind: 'ship',
    projects: ['harness'],
    state: 'delivered',
    doing: null,
    comingBack: null,
    note: null,
    notLanded: null,
    draft: null,
    limitResetsAt: null,
    stoppedOnAnErrorAt: null,
    waitsOn: { party: 'nobody', name: null, since: '2026-10-15T05:00:00Z', stale: false },
    ...changes,
  };
}
