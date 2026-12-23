import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { OngoingList } from './ongoing-list';
import { OngoingPlan, OngoingTask } from './sitrep';
import { ON_A_WORKER } from './sitrep.fixture';

const KEYED_LAMP: OngoingTask = {
  task: 'fit-lamp',
  key: 'DOCK-58',
  title: 'Fit the lamp',
  kind: 'ship',
  projects: ['harness'],
  state: 'working',
  doing: 'pipeline review',
  draft: null,
  comingBack: null,
  limitResetsAt: null,
  stoppedOnAnErrorAt: null,
  waitsOn: ON_A_WORKER,
};

const PLAN: OngoingPlan = {
  key: 'EDI-74',
  title: 'Light the harbour',
  project: 'harness',
  total: 2,
  stages: [
    { stage: 'working', count: 1 },
    { stage: 'landed', count: 1 },
  ],
  slices: [
    { number: 1, task: 'fit-lamp', title: 'Fit the lamp', stage: 'landed', ongoing: false, comingBack: null, stoppedOnAnErrorAt: null },
    { number: 2, task: 'paint-lamp', title: 'Paint the lamp', stage: 'working', ongoing: true, comingBack: null, stoppedOnAnErrorAt: null },
  ],
  next: null,
  waitsOn: ON_A_WORKER,
};

const UNKEYED_HORN: OngoingTask = { ...KEYED_LAMP, task: 'tune-horn', key: null, title: 'Tune the horn' };

describe('OngoingList', () => {
  let fixture: ComponentFixture<OngoingList>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(OngoingList);
  });

  it('leads a keyed task with its work key and shows an unkeyed task by its title alone', async () => {
    const list = await listed([KEYED_LAMP, UNKEYED_HORN]);

    expect(texts(list, '.sr-row__title')).toEqual(['DOCK-58 Fit the lamp', 'Tune the horn']);
    expect(texts(list, '.sr-row__key')).toEqual(['DOCK-58']);
  });

  it('marks a request still changing as coming back to the captain when it is ready', async () => {
    const list = await listed([{ ...KEYED_LAMP, state: 'changing', comingBack: 'pipeline review; steer 2 not acknowledged' }]);

    expect(texts(list, '.sr-row__back')).toEqual(['changing, back to you when it is ready: pipeline review; steer 2 not acknowledged']);
    expect(texts(list, '.sr-badge')).toEqual(['changing']);
    expect(list.querySelector('.sr-badge')?.classList).toContain('sr-badge--danger');
  });

  it('marks a worker stopped on the usage limit as waiting for the reset at its local time', async () => {
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    const list = await listed([{ ...KEYED_LAMP, state: 'usage limit', doing: 'stopped on the session limit', limitResetsAt: '2026-10-15T16:00:00Z' }]);

    expect(texts(list, '.sr-row__sub')[0]).toBe('stopped on the session limit until 18:00 CEST · ship · harness');
    expect(texts(list, '.sr-badge')).toEqual(['usage limit']);
  });

  it('marks a worker stopped on an error as a failure since its local time', async () => {
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    const list = await listed([{ ...KEYED_LAMP, state: 'error', doing: 'stopped on an error', stoppedOnAnErrorAt: '2026-12-03T18:35:00Z' }]);

    expect(texts(list, '.sr-row__sub')[0]).toBe('stopped on an error since 19:35 CET · ship · harness');
    expect(texts(list, '.sr-badge')).toEqual(['error']);
    expect(list.querySelector('.sr-badge')?.classList).toContain('sr-badge--danger');
  });

  it('gives the time of an error stop before the note on a stacked request', async () => {
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    const list = await listed([
      {
        ...KEYED_LAMP,
        state: 'error',
        doing: 'stopped on an error - targets feature/EDI-7, not the base: merging it does not land the work',
        stoppedOnAnErrorAt: '2026-12-03T18:35:00Z',
      },
    ]);

    expect(texts(list, '.sr-row__sub')[0]).toBe(
      'stopped on an error since 19:35 CET - targets feature/EDI-7, not the base: merging it does not land the work · ship · harness',
    );
  });

  it('shows the question a worker asks of EDI under its task, with how long it has waited', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T06:20:00Z');
    fixture.componentRef.setInput('workerQuestions', [
      { task: 'fit-lamp', title: 'Fit the lamp', projects: ['harness'], question: 'Which socket?', askedAt: '2026-10-15T06:00:00Z' },
    ]);
    const list = await listed([KEYED_LAMP, UNKEYED_HORN]);

    expect(texts(list, '.sr-row__asked')).toEqual(['waiting on me for 20 minutes: Which socket?']);
  });

  it('shows a plan as one row ahead of the tasks and no longer says nothing is underway', async () => {
    fixture.componentRef.setInput('plans', [PLAN]);
    const list = await listed([]);

    expect(texts(list, 'app-plan-row .sr-row__title')).toEqual(['EDI-74 plan Light the harbour']);
    expect(list.querySelector('.sr-empty')).toBeNull();
  });

  it('passes the question a worker of a plan slice asks on to the plan row', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T06:20:00Z');
    fixture.componentRef.setInput('workerQuestions', [
      { task: 'paint-lamp', title: 'Paint the lamp', projects: ['harness'], question: 'Which colour?', askedAt: '2026-10-15T06:00:00Z' },
    ]);
    fixture.componentRef.setInput('plans', [PLAN]);
    const list = await listed([]);

    expect(texts(list, 'app-plan-row .sr-row__asked')).toEqual(['Slice 2, Paint the lamp, waiting on me for 20 minutes: Which colour?']);
  });

  it('passes the page zone on to the plan row, which gives a slice stopped on an error its local time', async () => {
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    const stopped = { ...PLAN.slices[1], stoppedOnAnErrorAt: '2026-12-03T18:35:00Z' };
    fixture.componentRef.setInput('plans', [{ ...PLAN, slices: [PLAN.slices[0], stopped] }]);
    const list = await listed([]);

    expect(texts(list, 'app-plan-row .sr-plan__error')).toEqual(['Slice 2, Paint the lamp, stopped on an error since 19:35 CET']);
  });

  async function listed(tasks: OngoingTask[]): Promise<HTMLElement> {
    fixture.componentRef.setInput('tasks', tasks);
    await fixture.whenStable();
    return fixture.nativeElement;
  }
});

function texts(list: HTMLElement, selector: string): string[] {
  return Array.from(list.querySelectorAll(selector)).map((element) => element.textContent?.trim() ?? '');
}
