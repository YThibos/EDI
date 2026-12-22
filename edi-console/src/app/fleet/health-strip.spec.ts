import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Fleet, PrimaryHealth } from './fleet';
import { fleetFixture } from './fleet.fixture';
import { HealthStrip } from './health-strip';

const HEALTHY = fleetFixture();

describe('HealthStrip', () => {
  let fixture: ComponentFixture<HealthStrip>;

  beforeEach(() => {
    fixture = TestBed.createComponent(HealthStrip);
  });

  it('says that the primary session is live and since when its edi wait runs', async () => {
    const strip = await shown(HEALTHY);

    expect(facts(strip)).toEqual(['My primary session is live', 'My edi wait runs since 07:30 CEST']);
    expect(strip.querySelectorAll('.sr-health__fact--good')).toHaveLength(2);
    expect(strip.querySelector('.sr-health__fact--bad')).toBeNull();
  });

  it('says in red that no edi wait runs while tasks are in flight', async () => {
    const strip = await shown({ ...HEALTHY, primary: withoutAWait({ tasksInFlight: 2, waitMissing: true }) });
    const several = strip.querySelector('.sr-health__fact--bad')?.textContent;
    const one = (await shown({ ...HEALTHY, primary: withoutAWait({ tasksInFlight: 1, waitMissing: true }) })).querySelector('.sr-health__fact--bad')?.textContent;

    expect(several).toBe('No edi wait runs while 2 tasks are in flight');
    expect(one).toBe('No edi wait runs while 1 task is in flight');
  });

  it('says calmly that no session is live and nothing waits while nothing is in flight', async () => {
    const strip = await shown({ ...HEALTHY, primary: withoutAWait({ live: false }) });

    expect(facts(strip)).toEqual(['No primary session is live', 'No edi wait runs and no task is in flight']);
    expect(strip.querySelector('.sr-health__fact--good, .sr-health__fact--bad')).toBeNull();
  });

  it('shows the five-hour and weekly use with their resets and the reading\'s time', async () => {
    const strip = await shown(HEALTHY);

    expect(meters(strip)).toEqual([
      ['Five hours', '28%', 'resets at 11:10 CEST'],
      ['Week', '72%', 'resets at 2026-10-19 10:00 CEST'],
    ]);
    expect((strip.querySelector('.sr-meter__fill') as HTMLElement).style.width).toBe('28%');
    expect(strip.querySelector('.sr-health__read')?.textContent).toBe('read at 08:17 CEST');
    expect(strip.querySelector('.sr-meter--outdated')).toBeNull();
  });

  it('turns both meters grey and says so when the reading is outdated', async () => {
    const strip = await shown({ ...HEALTHY, usage: { ...HEALTHY.usage!, outdated: true } });

    expect(strip.querySelectorAll('.sr-meter--outdated')).toHaveLength(2);
    expect(strip.querySelector('.sr-health__read')?.textContent).toBe('read at 08:17 CEST, over ten minutes ago');
  });

  it('says that a limit is not named and that there is no reading yet', async () => {
    const withoutTheWeek = await shown({ ...HEALTHY, usage: { ...HEALTHY.usage!, weekly: null } });
    const week = meters(withoutTheWeek)[1];
    const withoutAReading = await shown({ ...HEALTHY, usage: null });

    expect(week).toEqual(['Week', 'not named', undefined]);
    expect(withoutAReading.querySelector('.sr-health__read')?.textContent).toBe('no reading yet');
    expect(withoutAReading.querySelector('app-usage-meter')).toBeNull();
  });

  async function shown(fleet: Fleet): Promise<HTMLElement> {
    fixture.componentRef.setInput('primary', fleet.primary);
    fixture.componentRef.setInput('usage', fleet.usage);
    fixture.componentRef.setInput('zone', fleet.zone);
    await fixture.whenStable();
    return fixture.nativeElement;
  }
});

function withoutAWait(changes: Partial<PrimaryHealth>): PrimaryHealth {
  return { live: true, ediWait: 'none', waitingSince: null, tasksInFlight: 0, waitMissing: false, ...changes };
}

function facts(strip: HTMLElement): (string | undefined)[] {
  return Array.from(strip.querySelectorAll('section:first-child .sr-health__fact')).map((fact) => fact.textContent?.trim());
}

function meters(strip: HTMLElement): (string | undefined)[][] {
  return Array.from(strip.querySelectorAll('.sr-meter')).map((meter) =>
    ['.sr-meter__name', '.sr-meter__used', '.sr-meter__reset'].map((part) => meter.querySelector(part)?.textContent?.trim()));
}
