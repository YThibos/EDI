import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { ConsoleHeader } from './console-header';
import { PresenceChoice, PresenceShown } from './sitrep';

describe('ConsoleHeader', () => {
  let fixture: ComponentFixture<ConsoleHeader>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(ConsoleHeader);
    fixture.componentRef.setInput('view', 'Sitrep');
  });

  it('shows the stardate clock in the machine’s zone, with the day apart so a phone can leave it out', async () => {
    fixture.componentRef.setInput('generated', '2026-10-25T01:30:00Z');
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    await fixture.whenStable();
    const header: HTMLElement = fixture.nativeElement;

    expect(header.querySelector('.sr-clock__sd')?.textContent).toBe('SD 2026.298 · 02:30 CET');
    expect(header.querySelector('.sr-clock__day')?.textContent).toBe('SD 2026.298 · ');
  });

  it('shows a dash before the core has said what time it is', async () => {
    await fixture.whenStable();
    const header: HTMLElement = fixture.nativeElement;

    expect(header.querySelector('.sr-clock__sd')?.textContent).toBe('-');
    expect(header.querySelector('.sr-clock__day')).toBeNull();
  });

  it('offers the four views as tabs and a link to the bridge, the Sitrep tab counting what waits on the captain and the Landed tab what landed', async () => {
    fixture.componentRef.setInput('waiting', 3);
    fixture.componentRef.setInput('landed', 7);
    await fixture.whenStable();
    const header: HTMLElement = fixture.nativeElement;

    expect(Array.from(header.querySelectorAll('.sr-view')).map((view) => [view.textContent?.trim(), view.getAttribute('href')])).toEqual([
      ['Sitrep3', '/'],
      ['Fleet', '/fleet'],
      ['Week', '/week'],
      ['Landed7', '/landed'],
      ['Bridge', '/bridge'],
    ]);
    expect(header.querySelector('.sr-view__count')?.textContent).toBe('3');
    expect(header.querySelector('.sr-view__count--calm')?.textContent).toBe('7');
  });

  it('names the view on screen beside the wordmark', async () => {
    fixture.componentRef.setInput('view', 'Fleet');
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).querySelector('h1.sr-brand__sub')?.textContent).toBe('Fleet');
  });

  it('gives the view’s name one width whichever view is on screen, so the tabs keep their place', async () => {
    const widths: string[] = [];
    for (const view of ['Sitrep', 'Fleet', 'Week', 'Sign in']) {
      fixture.componentRef.setInput('view', view);
      await fixture.whenStable();
      widths.push(getComputedStyle(subtitle()).width);
    }

    expect(widths[0]).not.toMatch(/^(auto)?$/);
    expect(new Set(widths).size).toBe(1);
  });

  it('keeps the tabs beside the brand and the presence beside the clock, signed in or out', async () => {
    await fixture.whenStable();
    expect(getComputedStyle(views()).marginRight).toBe('auto');

    fixture.componentRef.setInput('presence', { mode: 'present', demo: false, words: 'Present' });
    await fixture.whenStable();
    expect(getComputedStyle(views()).marginRight).toBe('auto');
    expect(getComputedStyle(presenceBlock()).marginLeft).not.toBe('auto');
  });

  it('shows the speech state beside the presence with its time, and an error with its words, off included', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T09:30:00Z');
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    fixture.componentRef.setInput('presence', { mode: 'present', demo: false, words: 'present' });
    fixture.componentRef.setInput('speech', { state: 'off', since: '2026-10-15T06:00:00Z', words: '' });
    await fixture.whenStable();
    const header: HTMLElement = fixture.nativeElement;
    const off = header.querySelector('.sr-speech');
    const offWords = [off?.textContent?.trim(), off?.getAttribute('title')];

    fixture.componentRef.setInput('speech', {
      state: 'error',
      since: '2026-10-14T21:15:00Z',
      words: 'the speech program is not installed, so it is started again within a minute',
    });
    await fixture.whenStable();
    const failed = header.querySelector('.sr-speech');

    expect(offWords).toEqual(['speech off 08:00', 'speech off since 08:00 CEST']);
    expect(failed?.textContent?.trim()).toBe('speech error 2026-10-14 23:15');
    expect(failed?.classList).toContain('sr-speech--error');
    expect(failed?.getAttribute('title')).toBe(
      'speech error since 2026-10-14 23:15 CEST - the speech program is not installed, so it is started again within a minute',
    );
  });

  it('opens the one settings panel from its Settings latch', async () => {
    fixture.componentRef.setInput('presence', { mode: 'present', demo: false, words: 'present' });
    let toggled = 0;
    fixture.componentInstance.settingsToggled.subscribe(() => toggled++);
    await fixture.whenStable();
    const latch = (fixture.nativeElement as HTMLElement).querySelector('.sr-latch') as HTMLButtonElement;

    latch.click();
    fixture.componentRef.setInput('settingsOpen', true);
    await fixture.whenStable();

    expect(latch.textContent?.trim()).toBe('Settings');
    expect(latch.getAttribute('aria-expanded')).toBe('true');
    expect(toggled).toBe(1);
  });

  it('leaves the count out while nothing waits', async () => {
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).querySelector('.sr-view__count')).toBeNull();
  });

  it('closes the Away form when the captain chooses another presence instead', async () => {
    const chosen: PresenceChoice[] = [];
    fixture.componentInstance.presenceChosen.subscribe((choice) => chosen.push(choice));
    await shownWith({ mode: 'present', demo: false, words: 'present' });
    await openAway('Carry on with the lamp.');

    button('Quiet').click();
    await fixture.whenStable();

    expect(chosen).toEqual(['quiet']);
    expect(header().querySelector('.sr-away')).toBeNull();
  });

  it.each([
    { turned: 'away', elsewhere: { mode: 'away', demo: false, words: 'away since 2026-10-15 08:20 CEST' } },
    { turned: 'a demo', elsewhere: { mode: 'present', demo: true, words: 'present for a demo until 2026-10-15 11:00 CEST' } },
  ] satisfies { turned: string; elsewhere: PresenceShown }[])('closes the Away form and forgets its words once the presence turns $turned elsewhere', async ({ elsewhere }) => {
    await shownWith({ mode: 'quiet', demo: false, words: 'quiet' });
    await openAway('Carry on with the lamp.');

    await shownWith(elsewhere);
    expect(header().querySelector('.sr-away')).toBeNull();
    await shownWith({ mode: 'quiet', demo: false, words: 'quiet' });
    button('Away').click();
    await fixture.whenStable();

    expect((header().querySelector('.sr-away__words') as HTMLInputElement).value).toBe('');
  });

  function subtitle(): HTMLElement {
    return (fixture.nativeElement as HTMLElement).querySelector('.sr-brand__sub')!;
  }

  function views(): HTMLElement {
    return (fixture.nativeElement as HTMLElement).querySelector('.sr-views')!;
  }

  function presenceBlock(): HTMLElement {
    return (fixture.nativeElement as HTMLElement).querySelector('.sr-presence')!;
  }

  async function shownWith(presence: PresenceShown): Promise<void> {
    fixture.componentRef.setInput('presence', presence);
    await fixture.whenStable();
  }

  async function openAway(words: string): Promise<void> {
    button('Away').click();
    await fixture.whenStable();
    const input = header().querySelector('.sr-away__words') as HTMLInputElement;
    input.value = words;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  function button(name: string): HTMLButtonElement {
    const found = Array.from(header().querySelectorAll<HTMLButtonElement>('.sr-presence__button')).find((each) => each.textContent?.trim() === name);
    if (!found) {
      throw new Error(`The header shows no ${name} button.`);
    }
    return found;
  }

  function header(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }
});
