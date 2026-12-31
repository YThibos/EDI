import { Component, computed, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { AccessNotice } from '../console/access-notice';
import { CaptainsList } from '../console/captains-list';
import { entriesOf } from '../console/captains-list-entries';
import { ChartedList } from '../console/charted-list';
import { CheckedForYou } from '../console/checked-for-you';
import { ConsoleHeader } from '../console/console-header';
import { HudStrip } from '../console/hud-strip';
import { OngoingList } from '../console/ongoing-list';
import { PageLook } from '../console/page-look';
import { ResearchDoneList } from '../console/research-done-list';
import { SettingsPanel } from '../console/settings-panel';
import { LimitStop, Sitrep } from '../console/sitrep';
import { SitrepReading } from '../console/sitrep-reading';
import { shipMoment, shipTime } from '../console/stardate';
import { StandingStillList } from '../console/standing-still-list';
import { UpdateLine } from '../console/update-line';
import { stepsOpenIn } from '../console/waiting';
import { WaitingOnOthersList } from '../console/waiting-on-others-list';
import { ColumnBorderHandle } from './column-border';
import { ColumnLayout } from './column-layout';

const STRIP = '52px';

@Component({
  selector: 'app-sitrep-page',
  imports: [RouterOutlet, AccessNotice, ConsoleHeader, SettingsPanel, HudStrip, CaptainsList, CheckedForYou, OngoingList, ChartedList, ResearchDoneList, WaitingOnOthersList, StandingStillList, UpdateLine, ColumnBorderHandle],
  templateUrl: './sitrep-page.html',
  styleUrl: './sitrep-page.css',
  providers: [SitrepReading, PageLook],
})
export class SitrepPage {
  protected readonly reading = inject(SitrepReading);
  protected readonly settingsOpen = signal(false);
  protected readonly columns = new ColumnLayout();
  protected readonly shipMoment = shipMoment;
  protected readonly entries = computed(() => {
    const sitrep = this.reading.sitrep();
    return sitrep ? entriesOf(sitrep) : [];
  });
  protected readonly nothingListed = computed(() => this.entries().length === 0);
  protected readonly listCount = computed(() => [`${this.reading.waiting()} waiting`, ...stepsOpenOn(this.reading.sitrep())].join(' · '));
  protected readonly needsTrack = computed(() => (this.nothingListed() ? STRIP : shareOfTheRow(this.columns.needsShare())));
  protected readonly chartedTrack = computed(() => (this.columns.chartedFolded() ? STRIP : shareOfTheRow(this.columns.chartedShare())));
  protected readonly chartedShown = computed(() => {
    const sitrep = this.reading.sitrep();
    return sitrep && sitrep.chartedTotal > sitrep.charted.length ? `showing ${sitrep.charted.length} of ${sitrep.chartedTotal}` : '';
  });
  protected readonly atWorkCount = computed(() => {
    const sitrep = this.reading.sitrep();
    return sitrep ? sitrep.atWork.length + sitrep.plansAtWork.length : 0;
  });
  protected readonly standingStillCount = computed(() => {
    const sitrep = this.reading.sitrep();
    return sitrep ? sitrep.standingStill.length + sitrep.plansStandingStill.length : 0;
  });
  protected readonly limitNotice = computed(() => {
    const sitrep = this.reading.sitrep();
    return sitrep?.usageLimit ? standingStillOn(sitrep.usageLimit, sitrep.zone) : null;
  });

  constructor() {
    inject(PageLook);
  }
}

function stepsOpenOn(sitrep: Sitrep | null): string[] {
  const open = stepsOpenIn(sitrep);
  if (open === 0) {
    return [];
  }
  return [open === 1 ? '1 step open' : `${open} steps open`];
}

function shareOfTheRow(share: number): string {
  return `minmax(0, ${(share * 100).toFixed(1)}%)`;
}

function standingStillOn(limit: LimitStop, zone: string): string {
  const until = limit.resetsAt ? `until ${shipTime(limit.resetsAt, zone)}` : 'until its window resets';
  const workers = limit.tasks.length === 1 ? '1 worker waits for the reset, and I resume it' : `${limit.tasks.length} workers wait for the reset, and I resume them`;
  return `The fleet stands still on the usage limit ${until}: ${workers} then.`;
}
