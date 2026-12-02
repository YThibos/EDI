import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { FinishingList } from './finishing-list';
import { FinishingTask } from './sitrep';

const MERGED_LAMP: FinishingTask = {
  task: 'fit-lamp',
  key: 'DOCK-58',
  title: 'Fit the lamp',
  kind: 'ship',
  projects: ['harness'],
  state: 'not landed',
  note: null,
  notLanded: '1 commit not landed: commit b30e15a9f1c2 "Amend the lamp\'s record"',
  draft: null,
};

const LANDED_HORN: FinishingTask = { ...MERGED_LAMP, task: 'tune-horn', key: null, title: 'Tune the horn', state: 'landed', notLanded: null };

describe('FinishingList', () => {
  let fixture: ComponentFixture<FinishingList>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(FinishingList);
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

  async function listed(tasks: FinishingTask[]): Promise<HTMLElement> {
    fixture.componentRef.setInput('tasks', tasks);
    await fixture.whenStable();
    return fixture.nativeElement;
  }
});

function texts(list: Element, selector: string): string[] {
  return Array.from(list.querySelectorAll(selector)).map((element) => element.textContent?.trim() ?? '');
}
