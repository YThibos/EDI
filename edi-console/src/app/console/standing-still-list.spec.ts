import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { StandingStill } from './sitrep';
import { StandingStillList } from './standing-still-list';

const MERGED_LAMP: StandingStill = {
  task: 'fit-lamp',
  key: 'DOCK-58',
  title: 'Fit the lamp',
  kind: 'ship',
  projects: ['harness'],
  state: 'not landed',
  doing: null,
  comingBack: null,
  note: null,
  notLanded: '1 commit not landed: commit b30e15a9f1c2 "Amend the lamp\'s record"',
  draft: null,
  limitResetsAt: null,
  stoppedOnAnErrorAt: null,
  waitsOn: { party: 'nobody', name: null, since: '2026-10-14T09:00:00Z', stale: true },
};

const LANDED_HORN: StandingStill = { ...MERGED_LAMP, task: 'tune-horn', key: null, title: 'Tune the horn', state: 'landed', notLanded: null };

describe('StandingStillList', () => {
  let fixture: ComponentFixture<StandingStillList>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(StandingStillList);
  });

  it('shows the question a worker of a merged task asks of EDI under that task, with how long it has waited', async () => {
    fixture.componentRef.setInput('generated', '2026-10-15T06:20:00Z');
    fixture.componentRef.setInput('workerQuestions', [
      { task: 'fit-lamp', title: 'Fit the lamp', projects: ['harness'], question: 'Which commit lands the record?', askedAt: '2026-10-15T06:00:00Z' },
    ]);
    const list = await listed([MERGED_LAMP, LANDED_HORN]);

    const rows = Array.from(list.querySelectorAll('.sr-row'));
    expect(rows.map((row) => texts(row, '.sr-row__asked'))).toEqual([['waiting on me for 20 minutes: Which commit lands the record?'], []]);
  });

  it('says a task standing still whose worker stopped on an error is stopped since the local time of its stop', async () => {
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    const list = await listed([{ ...LANDED_HORN, state: 'delivered', stoppedOnAnErrorAt: '2026-12-03T18:35:00Z' }, MERGED_LAMP]);

    const rows = Array.from(list.querySelectorAll('.sr-row'));
    expect(rows.map((row) => texts(row, '.sr-row__error'))).toEqual([['stopped on an error since 19:35 CET'], []]);
  });

  async function listed(tasks: StandingStill[]): Promise<HTMLElement> {
    fixture.componentRef.setInput('tasks', tasks);
    await fixture.whenStable();
    return fixture.nativeElement;
  }
});

function texts(list: Element, selector: string): string[] {
  return Array.from(list.querySelectorAll(selector)).map((element) => element.textContent?.trim() ?? '');
}
