import { Component, computed, effect, input, output, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { PresenceChoice, PresenceShown, SpeechShown } from './sitrep';
import { shipDay, shipMomentBesideTheClock, shipMomentSeenFrom, shipTime } from './stardate';

@Component({
  selector: 'app-console-header',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './console-header.html',
  styleUrl: './console-header.css',
})
export class ConsoleHeader {
  readonly view = input.required<string>();
  readonly generated = input<string | null>(null);
  readonly zone = input<string | null>(null);
  readonly machine = input<string | null>(null);
  readonly presence = input<PresenceShown | null>(null);
  readonly speech = input<SpeechShown | null>(null);
  readonly settingsOpen = input(false);
  readonly waiting = input(0);
  readonly landed = input(0);
  readonly showsSettings = input(true);
  readonly presenceChosen = output<PresenceChoice>();
  readonly awayChosen = output<string>();
  readonly settingsToggled = output<void>();

  protected readonly day = computed(() => shipDay(this.generated() ?? '', this.zone() ?? ''));
  protected readonly time = computed(() => shipTime(this.generated() ?? '-', this.zone() ?? ''));
  protected readonly mode = computed(() => {
    const presence = this.presence();
    if (!presence) {
      return null;
    }
    return presence.demo ? 'demo' : presence.mode;
  });
  protected readonly speechSince = computed(() => {
    const speech = this.speech();
    return speech ? shipMomentBesideTheClock(speech.since, this.generated() ?? '', this.zone() ?? '') : '';
  });
  protected readonly speechWords = computed(() => {
    const speech = this.speech();
    if (!speech) {
      return '';
    }
    const since = shipMomentSeenFrom(speech.since, this.generated() ?? '', this.zone() ?? '');
    return [`speech ${speech.state} since ${since}`, speech.words].filter((words) => words).join(' - ');
  });
  protected readonly awayOffered = computed(() => this.mode() === 'present' || this.mode() === 'quiet');
  protected readonly awayOpen = signal(false);
  protected readonly mandate = signal('');

  constructor() {
    effect(() => {
      if (!this.awayOffered()) {
        this.closeAway();
      }
    });
  }

  protected choose(choice: PresenceChoice): void {
    this.closeAway();
    this.presenceChosen.emit(choice);
  }

  protected goAway(): void {
    this.awayChosen.emit(this.mandate().trim());
    this.closeAway();
  }

  protected closeAway(): void {
    this.awayOpen.set(false);
    this.mandate.set('');
  }
}
