import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, output, signal } from '@angular/core';
import { Observable, fromEvent } from 'rxjs';

import { refusalOf } from './answer-sentence';
import { ConsoleApi } from './console-api';
import { Delivery, NumberSetting, SLIDERS, SpeechSettingsShown, deliveryChange, sameDelivery, shareOfTheRange, shownValue } from './speech';

@Component({
  selector: 'app-speech-desk',
  templateUrl: './speech-desk.html',
  styleUrls: ['./desk.css', './speech-desk.css'],
})
export class SpeechDesk {
  readonly closed = output<void>();

  private readonly api = inject(ConsoleApi);

  protected readonly sliders = SLIDERS;
  protected readonly shareOfTheRange = shareOfTheRange;
  protected readonly shownValue = shownValue;
  protected readonly kept = signal<SpeechSettingsShown | null>(null);
  protected readonly draft = signal<Delivery | null>(null);
  protected readonly sending = signal(false);
  protected readonly justKept = signal(false);
  protected readonly sampleAsked = signal(false);
  protected readonly refusal = signal<string | null>(null);
  protected readonly changed = computed(() => {
    const kept = this.kept();
    const draft = this.draft();
    return !!kept && !!draft && !sameDelivery(kept.delivery, draft);
  });
  protected readonly settled = computed(() => {
    const kept = this.kept();
    const draft = this.draft();
    return !!kept && !!draft && sameDelivery(kept.settled, draft);
  });

  constructor() {
    this.read();
    const focus = fromEvent(window, 'focus').subscribe(() => this.readUnlessChanged());
    inject(DestroyRef).onDestroy(() => focus.unsubscribe());
  }

  protected switchTo(on: boolean): void {
    if (this.kept()?.on !== on) {
      this.send(this.api.switchSpeech(on), () => this.justKept.set(false));
    }
  }

  protected choose(setting: 'voice' | 'character', value: string): void {
    this.change({ [setting]: value });
  }

  protected slide(setting: NumberSetting, value: string): void {
    this.change({ [setting]: Number(value) });
  }

  protected keep(event: Event): void {
    event.preventDefault();
    const kept = this.kept();
    const draft = this.draft();
    if (kept && draft && this.changed() && !this.sending()) {
      this.send(this.api.keepSpeech(deliveryChange(kept.delivery, draft)), () => this.justKept.set(true));
    }
  }

  protected undo(): void {
    const kept = this.kept();
    if (kept) {
      this.draft.set({ ...kept.delivery });
    }
  }

  protected backToTheSettledVoice(): void {
    const kept = this.kept();
    if (kept) {
      this.draft.set({ ...kept.settled });
      this.justKept.set(false);
    }
  }

  protected hearTheSample(): void {
    const kept = this.kept();
    const draft = this.draft();
    if (kept && draft) {
      this.send(this.api.hearSpeech(deliveryChange(kept.delivery, draft)), () => this.sampleAsked.set(true));
    }
  }

  private read(): void {
    this.api.speech().subscribe({
      next: (settings) => this.shown(settings),
      error: (refused: HttpErrorResponse) => this.refusal.set(refusalOf(refused)),
    });
  }

  private readUnlessChanged(): void {
    if (!this.changed() && !this.sending()) {
      this.read();
    }
  }

  private change(setting: Partial<Delivery>): void {
    this.draft.update((draft) => draft && { ...draft, ...setting });
    this.justKept.set(false);
    this.sampleAsked.set(false);
  }

  private send(request: Observable<SpeechSettingsShown>, afterwards: () => void): void {
    this.refusal.set(null);
    this.sending.set(true);
    request.subscribe({
      next: (settings) => {
        this.sending.set(false);
        this.shown(settings);
        afterwards();
      },
      error: (refused: HttpErrorResponse) => this.refused(refused),
    });
  }

  private shown(settings: SpeechSettingsShown): void {
    this.refusal.set(null);
    const keepsTheDraft = this.changed();
    this.kept.set(settings);
    if (!keepsTheDraft) {
      this.draft.set({ ...settings.delivery });
    }
  }

  private refused(response: HttpErrorResponse): void {
    this.sending.set(false);
    this.refusal.set(refusalOf(response));
  }
}
