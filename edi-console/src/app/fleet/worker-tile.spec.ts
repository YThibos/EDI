import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { WorkerInView } from './fleet';
import { workerFixture } from './fleet.fixture';
import { WorkerTile } from './worker-tile';

describe('WorkerTile', () => {
  let fixture: ComponentFixture<WorkerTile>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(WorkerTile);
  });

  it('shows the worker\'s state, model, effort, context and the last lines of its pane in their colours', async () => {
    const tile = await shown(workerFixture());

    expect(textOf(tile, '.sr-tile__title')).toBe('EDI-31 Fit the lamp');
    expect(tile.querySelector('.sr-row__open')?.getAttribute('href')).toBe('/task/fit-lamp/live');
    expect(textOf(tile, '.sr-badge--online')).toBe('busy');
    expect(textOf(tile, '.sr-tile__sub')).toBe('fit-lamp#1 · since 08:02 CEST');
    expect(facts(tile)).toEqual({ Model: 'claude-opus-5-5', Effort: 'high', Context: '41%' });
    expect(Array.from(tile.querySelectorAll('.sr-pane__line')).map((line) => line.textContent)).toEqual(['The lamp is lit', 'Trimming the wick']);
    expect((tile.querySelector('.sr-pane__line span') as HTMLElement).style.color).toBe('rgb(255, 100, 121)');
    expect(tile.querySelector('.sr-tile__high')).toBeNull();
  });

  it('dates a state that began or ends on another day', async () => {
    const idle = textOf(await shown(workerFixture({ state: { word: 'idle', relation: 'since', at: '2026-10-14T06:02:00Z', why: null } })), '.sr-tile__sub');
    const parked = textOf(await shown(workerFixture({ state: { word: 'usage limit', relation: 'until', at: '2026-10-19T08:00:00Z', why: null } })), '.sr-tile__sub');

    expect(idle).toBe('fit-lamp#1 · since 2026-10-14 08:02 CEST');
    expect(parked).toBe('fit-lamp#1 · until 2026-10-19 10:00 CEST');
  });

  it('shows a high context in amber and says that it is high', async () => {
    const tile = await shown(workerFixture({ context: { percentage: 84, high: true } }));

    expect(textOf(tile, '.sr-tile__high')).toBe('84% · high');
  });

  it('says why a worker is dead, and that its context, effort flag and pane are unknown', async () => {
    const tile = await shown(workerFixture({
      state: { word: 'dead', relation: null, at: null, why: 'its window closed' },
      effort: null,
      context: null,
      lastLines: [],
    }));

    expect(textOf(tile, '.sr-badge--danger')).toBe('dead');
    expect(textOf(tile, '.sr-tile__sub')).toBe('fit-lamp#1 · its window closed');
    expect(facts(tile)).toEqual({ Model: 'claude-opus-5-5', Effort: 'no flag', Context: 'not read yet' });
    expect(textOf(tile, '.sr-tile__pane')).toBe('Its pane shows nothing.');
  });

  async function shown(worker: WorkerInView): Promise<HTMLElement> {
    fixture.componentRef.setInput('worker', worker);
    fixture.componentRef.setInput('generated', '2026-10-15T06:17:35Z');
    fixture.componentRef.setInput('zone', 'Europe/Brussels');
    await fixture.whenStable();
    return fixture.nativeElement;
  }
});

function textOf(tile: HTMLElement, selector: string): string | undefined {
  return tile.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();
}

function facts(tile: HTMLElement): Record<string, string> {
  return Object.fromEntries(Array.from(tile.querySelectorAll('.sr-tile__facts > div')).map((fact) =>
    [fact.querySelector('dt')?.textContent?.trim() ?? '', fact.querySelector('dd')?.textContent?.trim() ?? '']));
}
