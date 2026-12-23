import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { PlanRow } from './plan-row';
import { OngoingPlan } from './sitrep';
import { ON_A_WORKER } from './sitrep.fixture';

const HARBOUR: OngoingPlan = {
  key: 'EDI-74',
  title: 'Light the harbour',
  project: 'harness',
  total: 6,
  stages: [
    { stage: 'queued', count: 3 },
    { stage: 'working', count: 1 },
    { stage: 'landed', count: 2 },
  ],
  slices: [
    { number: 1, task: 'fit-lamp', title: 'Fit the lamp', stage: 'landed', ongoing: false, comingBack: null, stoppedOnAnErrorAt: null },
    { number: 2, task: 'paint-lamp', title: 'Paint the lamp', stage: 'landed', ongoing: false, comingBack: null, stoppedOnAnErrorAt: null },
    { number: 3, task: 'oil-gate', title: 'Oil the gate', stage: 'working', ongoing: true, comingBack: null, stoppedOnAnErrorAt: null },
    { number: 4, task: 'tune-horn', title: 'Tune the horn', stage: 'queued', ongoing: false, comingBack: null, stoppedOnAnErrorAt: null },
    { number: 5, task: 'scrub-deck', title: 'Scrub the deck', stage: 'queued', ongoing: false, comingBack: null, stoppedOnAnErrorAt: null },
    { number: 6, task: 'raise-flag', title: 'Raise the flag', stage: 'queued', ongoing: false, comingBack: null, stoppedOnAnErrorAt: null },
  ],
  next: { number: 4, title: 'Tune the horn', waitsFor: 'after 3 merged' },
  waitsOn: ON_A_WORKER,
};

describe('PlanRow', () => {
  let fixture: ComponentFixture<PlanRow>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(PlanRow);
  });

  it('shows the plan as one row with its key, title, counts by stage and how many have landed', async () => {
    const row = await shown(HARBOUR);

    expect(text(row, '.sr-row__title')).toBe('EDI-74 plan Light the harbour');
    expect(text(row, '.sr-row__sub')).toBe('3 queued · 1 working · 2 landed · harness');
    expect(text(row, '.sr-badge')).toBe('2 of 6 landed');
  });

  it('draws one cell per slice in the colour of its stage', async () => {
    const row = await shown(HARBOUR);

    const cells = Array.from(row.querySelectorAll('.sr-plan__cell')).map((cell) => cell.className);
    expect(cells).toHaveLength(6);
    expect(cells[0]).toContain('sr-plan__cell--landed');
    expect(cells[2]).toContain('sr-plan__cell--working');
    expect(cells[5]).toContain('sr-plan__cell--queued');
    expect(row.querySelector('.sr-plan__cell')?.getAttribute('title')).toBe('Slice 1, Fit the lamp: landed');
  });

  it('says in the first person which slice I take next and what it waits for', async () => {
    const row = await shown(HARBOUR);

    expect(texts(row, '.sr-row__sub')[1]).toBe('Next I take slice 4, Tune the horn: after 3 merged.');
  });

  it('leaves the next slice out once none is queued', async () => {
    const row = await shown({ ...HARBOUR, next: null });

    expect(texts(row, '.sr-row__sub')).toHaveLength(1);
  });

  it('opens the slices on a click, each linking to its task panel, and closes them on a second click', async () => {
    const row = await shown(HARBOUR);

    expect(row.querySelector('.sr-plan__slices')).toBeNull();
    click(row);
    await fixture.whenStable();

    expect(texts(row, '.sr-plan__slice .sr-row__open')).toEqual(['Fit the lamp', 'Paint the lamp', 'Oil the gate', 'Tune the horn', 'Scrub the deck', 'Raise the flag']);
    expect(row.querySelector('.sr-plan__slice a')?.getAttribute('href')).toBe('/task/fit-lamp');
    expect(texts(row, '.sr-plan__slice .sr-badge')[2]).toBe('working');
    expect(row.querySelector('.sr-plan__toggle')?.getAttribute('aria-expanded')).toBe('true');
    click(row);
    await fixture.whenStable();
    expect(row.querySelector('.sr-plan__slices')).toBeNull();
  });

  it('says under a changing slice why it is changing and that it comes back when it is ready', async () => {
    const changing = { ...HARBOUR.slices[2], stage: 'changing', ongoing: true, comingBack: 'checks failing on its head' };
    const row = await shown({ ...HARBOUR, slices: HARBOUR.slices.map((slice) => (slice.number === 3 ? changing : slice)) });
    click(row);
    await fixture.whenStable();

    expect(texts(row, '.sr-plan__back')).toEqual(['changing, back to you when it is ready: checks failing on its head']);
    expect(row.querySelectorAll('.sr-plan__slice')[2].querySelector('.sr-plan__back')).not.toBeNull();
  });

  it('shows the question a worker of a slice asks while the slices are closed, naming the slice and how long it has waited', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T06:20:00Z');
    fixture.componentRef.setInput('workerQuestions', [
      { task: 'oil-gate', title: 'Oil the gate', projects: ['harness'], question: 'Which oil?', askedAt: '2026-10-15T06:00:00Z' },
      { task: 'lone-buoy', title: 'Paint the buoy', projects: ['harness'], question: 'Which red?', askedAt: '2026-10-15T06:10:00Z' },
    ]);
    const row = await shown(HARBOUR);

    expect(row.querySelector('.sr-plan__slices')).toBeNull();
    expect(texts(row, '.sr-row__asked')).toEqual(['Slice 3, Oil the gate, waiting on me for 20 minutes: Which oil?']);
  });

  it('leaves the question of a slice already handed over to its finishing row', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T06:20:00Z');
    fixture.componentRef.setInput('workerQuestions', [
      { task: 'paint-lamp', title: 'Paint the lamp', projects: ['harness'], question: 'Which tag?', askedAt: '2026-10-15T06:00:00Z' },
      { task: 'oil-gate', title: 'Oil the gate', projects: ['harness'], question: 'Which oil?', askedAt: '2026-10-15T06:00:00Z' },
    ]);
    const handedOver = { ...HARBOUR.slices[1], stage: 'ready', ongoing: false };
    const row = await shown({ ...HARBOUR, slices: HARBOUR.slices.map((slice) => (slice.number === 2 ? handedOver : slice)) });

    expect(texts(row, '.sr-row__asked')).toEqual(['Slice 3, Oil the gate, waiting on me for 20 minutes: Which oil?']);
  });

  it('keeps the question of a handed-over slice whose request is coming back, since no other row shows it', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T06:20:00Z');
    fixture.componentRef.setInput('workerQuestions', [
      { task: 'paint-lamp', title: 'Paint the lamp', projects: ['harness'], question: 'Which tag?', askedAt: '2026-10-15T06:00:00Z' },
    ]);
    const comingBack = { ...HARBOUR.slices[1], stage: 'delivered', ongoing: true, comingBack: 'its pipeline is still at work in its review step' };
    const row = await shown({ ...HARBOUR, slices: HARBOUR.slices.map((slice) => (slice.number === 2 ? comingBack : slice)) });

    expect(texts(row, '.sr-row__asked')).toEqual(['Slice 2, Paint the lamp, waiting on me for 20 minutes: Which tag?']);
  });

  it('shows a slice whose worker is stopped on an error while the slices are closed, since its stop at the local time', async () => {
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    const stopped = { ...HARBOUR.slices[2], stoppedOnAnErrorAt: '2026-12-03T18:35:00Z' };
    const row = await shown({ ...HARBOUR, slices: HARBOUR.slices.map((slice) => (slice.number === 3 ? stopped : slice)) });

    expect(row.querySelector('.sr-plan__slices')).toBeNull();
    expect(texts(row, '.sr-plan__error')).toEqual(['Slice 3, Oil the gate, stopped on an error since 19:35 CET']);
  });

  it('marks no slice as stopped on an error while every worker of the plan is at work', async () => {
    const row = await shown(HARBOUR);

    expect(row.querySelector('.sr-plan__error')).toBeNull();
  });

  it('draws a dropped slice apart from one still queued', async () => {
    const dropped = { ...HARBOUR.slices[4], stage: 'dropped' };
    const row = await shown({ ...HARBOUR, slices: HARBOUR.slices.map((slice) => (slice.number === 5 ? dropped : slice)) });

    const cells = row.querySelectorAll('.sr-plan__cell');
    expect(cells[4].classList).toContain('sr-plan__cell--dropped');
    expect(getComputedStyle(cells[4]).borderTopStyle).toBe('dashed');
    expect(getComputedStyle(cells[3]).borderTopStyle).not.toBe('dashed');
  });

  async function shown(plan: OngoingPlan): Promise<HTMLElement> {
    fixture.componentRef.setInput('plan', plan);
    await fixture.whenStable();
    return fixture.nativeElement;
  }
});

function click(row: HTMLElement): void {
  row.querySelector<HTMLButtonElement>('.sr-plan__toggle')?.click();
}

function text(row: HTMLElement, selector: string): string {
  return texts(row, selector)[0] ?? '';
}

function texts(row: HTMLElement, selector: string): string[] {
  return Array.from(row.querySelectorAll(selector)).map((element) => (element.textContent ?? '').replace(/\s+/g, ' ').trim());
}
