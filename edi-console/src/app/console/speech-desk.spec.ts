import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { SpeechDesk } from './speech-desk';
import { SETTLED, speechFixture } from './speech.fixture';

describe('SpeechDesk', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('starts on the speech EDI keeps: the switch, the voice, the character, the longest spoken length and four sliders within their ranges', async () => {
    const desk = (await opened()).nativeElement as HTMLElement;

    expect(pressed(desk)).toEqual(['On', 'room']);
    expect(voice(desk).value).toBe('bf_emma');
    expect(Array.from(voice(desk).options).map((option) => option.value)).toEqual([
      'bf_alice',
      'bf_emma',
      'bf_isabella',
      'bf_lily',
      'bm_daniel',
      'bm_fable',
      'bm_george',
      'bm_lewis',
    ]);
    expect(texts(desk, '.sr-slider__name')).toEqual(['Voice', 'Character', 'Longest spoken', 'Speed', 'Melody', 'Pitch', 'Effect strength']);
    expect(sliders(desk).map((slider) => [slider.min, slider.max, slider.step, slider.value])).toEqual([
      ['0.5', '2', '0.05', '0.9'],
      ['0', '3', '0.1', '1.7'],
      ['-6', '6', '0.5', '-2'],
      ['0', '2', '0.05', '1.5'],
    ]);
    expect(texts(desk, '.sr-slider__level')).toEqual(['0.9×', '1.7×', '-2 st', '1.5']);
    expect([longest(desk).min, longest(desk).max, longest(desk).value]).toEqual(['100', '10000', '600']);
    expect(button(desk, 'Keep').disabled).toBe(true);
    expect(button(desk, 'Undo').disabled).toBe(true);
    expect(button(desk, 'Settled voice').disabled).toBe(true);
    expect(button(desk, 'Hear a sample').disabled).toBe(false);
  });

  it('keeps only the settings changed, through the same core change as edi speech set', async () => {
    const fixture = await opened();
    const desk = fixture.nativeElement as HTMLElement;

    slide(sliders(desk)[2], '-1');
    button(desk, 'even').click();
    choose(voice(desk), 'bf_lily');
    type(longest(desk), '10000');
    await fixture.whenStable();
    expect(texts(desk, '.sr-slider__level')[2]).toBe('-1 st');

    button(desk, 'Keep').click();
    const kept = http.expectOne({ method: 'POST', url: '/api/speech' });
    expect(kept.request.headers.get('X-EDI-Console')).toBe('1');
    expect(kept.request.body).toEqual({ change: ['voice', 'bf_lily', 'pitch', '-1', 'character', 'even', 'longestSpoken', '10000'] });
    kept.flush(speechFixture({ delivery: { ...SETTLED, voice: 'bf_lily', pitch: -1, character: 'even', longestSpoken: 10000 } }));
    await fixture.whenStable();

    expect(text(desk, '.sr-queued')).toBe('kept');
    expect(button(desk, 'Keep').disabled).toBe(true);
    expect(button(desk, 'Settled voice').disabled).toBe(false);
  });

  it('switches speech at once, and waits with the sample while speech is off', async () => {
    const fixture = await opened();
    const desk = fixture.nativeElement as HTMLElement;

    button(desk, 'Off').click();
    const switched = http.expectOne({ method: 'POST', url: '/api/speech' });
    expect(switched.request.body).toEqual({ to: 'off' });
    switched.flush(speechFixture({ on: false }));
    await fixture.whenStable();

    expect(pressed(desk)).toEqual(['Off', 'room']);
    expect(button(desk, 'Hear a sample').disabled).toBe(true);
    expect(desk.textContent).toContain('Speech is off, so nothing is spoken and the sample waits until it is on.');

    button(desk, 'Off').click();
    http.expectNone({ method: 'POST', url: '/api/speech' });
  });

  it('speaks the sample sentence as set on the desk without keeping it', async () => {
    const fixture = await opened();
    const desk = fixture.nativeElement as HTMLElement;

    slide(sliders(desk)[0], '1.1');
    button(desk, 'Hear a sample').click();
    const sample = http.expectOne({ method: 'POST', url: '/api/speech/sample' });
    expect(sample.request.headers.get('X-EDI-Console')).toBe('1');
    expect(sample.request.body).toEqual({ change: ['speed', '1.1'] });
    sample.flush(speechFixture());
    await fixture.whenStable();

    expect(desk.textContent).toContain('The sample sentence is spoken as set here, not yet kept.');
    expect(sliders(desk)[0].value).toBe('1.1');
    expect(button(desk, 'Keep').disabled).toBe(false);
  });

  it('takes every setting back to the settled voice, and the change back to what EDI keeps on undo', async () => {
    const changed = { ...SETTLED, voice: 'bm_george', speed: 1.2, effect: 0 };
    const fixture = await opened(speechFixture({ delivery: changed }));
    const desk = fixture.nativeElement as HTMLElement;

    button(desk, 'Settled voice').click();
    await fixture.whenStable();
    expect(voice(desk).value).toBe('bf_emma');
    expect(sliders(desk).map((slider) => slider.value)).toEqual(['0.9', '1.7', '-2', '1.5']);

    button(desk, 'Undo').click();
    await fixture.whenStable();
    expect(voice(desk).value).toBe('bm_george');
    expect(sliders(desk).map((slider) => slider.value)).toEqual(['1.2', '1.7', '-2', '0']);
  });

  it('reads speech again when the window regains focus, unless a change waits to be kept', async () => {
    const fixture = await opened();
    const desk = fixture.nativeElement as HTMLElement;

    window.dispatchEvent(new Event('focus'));
    http.expectOne({ method: 'GET', url: '/api/speech' }).flush(speechFixture({ delivery: { ...SETTLED, pitch: 0 } }));
    await fixture.whenStable();
    expect(sliders(desk)[2].value).toBe('0');

    slide(sliders(desk)[2], '1');
    window.dispatchEvent(new Event('focus'));
    http.expectNone({ method: 'GET', url: '/api/speech' });
  });

  it('shows the core’s refusal, which names the range, when it does not keep the change', async () => {
    const fixture = await opened();
    const desk = fixture.nativeElement as HTMLElement;

    type(longest(desk), '50');
    await fixture.whenStable();
    button(desk, 'Keep').click();
    http.expectOne({ method: 'POST', url: '/api/speech' }).flush("Speech's longest spoken length runs from 100 to 10000, not 50.\n", {
      status: 400,
      statusText: 'Bad Request',
    });
    await fixture.whenStable();

    expect(text(desk, '.sr-desk__refusal')).toBe("Speech's longest spoken length runs from 100 to 10000, not 50.");
    expect(button(desk, 'Keep').disabled).toBe(false);
  });

  async function opened(speech = speechFixture()): Promise<ComponentFixture<SpeechDesk>> {
    const fixture = TestBed.createComponent(SpeechDesk);
    http.expectOne({ method: 'GET', url: '/api/speech' }).flush(speech);
    await fixture.whenStable();
    return fixture;
  }
});

function sliders(desk: HTMLElement): HTMLInputElement[] {
  return Array.from(desk.querySelectorAll<HTMLInputElement>('.sr-slider input'));
}

function voice(desk: HTMLElement): HTMLSelectElement {
  return desk.querySelector('select') as HTMLSelectElement;
}

function longest(desk: HTMLElement): HTMLInputElement {
  return desk.querySelector('input[type="number"]') as HTMLInputElement;
}

function slide(slider: HTMLInputElement, value: string): void {
  slider.value = value;
  slider.dispatchEvent(new Event('input'));
}

function choose(select: HTMLSelectElement, value: string): void {
  select.value = value;
  select.dispatchEvent(new Event('change'));
}

function type(input: HTMLInputElement, value: string): void {
  input.value = value;
  input.dispatchEvent(new Event('change'));
}

function button(desk: HTMLElement, label: string): HTMLButtonElement {
  return Array.from(desk.querySelectorAll('button')).find((candidate) => candidate.textContent?.trim() === label) as HTMLButtonElement;
}

function pressed(desk: HTMLElement): string[] {
  return texts(desk, '[aria-pressed="true"]');
}

function text(desk: HTMLElement, selector: string): string {
  return desk.querySelector(selector)?.textContent?.trim() ?? '';
}

function texts(desk: HTMLElement, selector: string): string[] {
  return Array.from(desk.querySelectorAll(selector)).map((element) => element.textContent?.trim() ?? '');
}
