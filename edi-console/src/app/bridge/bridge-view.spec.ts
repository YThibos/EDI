import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { EVENT_SOURCES } from '../console/fleet-stream';
import { sitrepFixture } from '../console/sitrep.fixture';
import { Bridge } from './bridge';
import { BridgeView } from './bridge-view';

const PICTURED: Bridge = { visor: 'idle', still: '/api/bridge/still', loop: '/api/bridge/loop', arrival: '/api/bridge/arrival' };
const BARE: Bridge = { visor: 'idle', still: null, loop: null, arrival: null };

class StubEventSource {
  static latest: StubEventSource;
  onopen: (() => void) | null = null;
  onerror: (() => void) | null = null;
  changed: () => void = () => undefined;

  constructor() {
    StubEventSource.latest = this;
  }

  addEventListener(_name: string, listener: () => void): void {
    this.changed = listener;
  }

  close(): void {
    return;
  }
}

class StubMotionQuery extends EventTarget {
  matches = false;

  turn(reduced: boolean): void {
    this.matches = reduced;
    this.dispatchEvent(new Event('change'));
  }
}

describe('BridgeView', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<BridgeView>;
  let page: HTMLElement;
  let motion: StubMotionQuery;

  beforeEach(() => {
    motion = new StubMotionQuery();
    vi.stubGlobal('matchMedia', () => motion);
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: EVENT_SOURCES, useValue: () => new StubEventSource() }],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(BridgeView);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture.destroy();
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('shows the state line on the plain background when no media are configured', () => {
    answers(BARE);

    expect(state()).toBe('All is quiet');
    expect(page.querySelectorAll('img, video')).toHaveLength(0);
  });

  it.each([
    { visor: 'idle', words: 'All is quiet' },
    { visor: 'question', words: 'Something waits on you' },
    { visor: 'working', words: 'Work is under way' },
  ] satisfies { visor: Bridge['visor']; words: string }[])('follows the visor to $visor in words and accent, without a reload', ({ visor, words }) => {
    answers(BARE);

    StubEventSource.latest.changed();
    answers({ ...BARE, visor });

    expect(state()).toBe(words);
    expect(page.querySelector('.sr-bridge')?.getAttribute('data-visor')).toBe(visor);
  });

  it('plays the arrival once over the still, then the loop, both without sound', () => {
    answers(PICTURED);

    expect(page.querySelector('img')?.getAttribute('src')).toBe('/api/bridge/still');
    expect(clips()).toEqual(['arrival']);
    expect(clip('arrival').muted).toBe(true);
    expect(clip('arrival').loop).toBe(false);

    happens('arrival', 'ended');
    expect(clips()).toEqual(['loop', 'arrival']);
    expect(clip('loop').muted).toBe(true);
    expect(clip('loop').loop).toBe(true);

    happens('loop', 'playing');
    expect(clips()).toEqual(['loop']);

    StubEventSource.latest.changed();
    answers({ ...PICTURED, visor: 'working' });
    expect(clips()).toEqual(['loop']);
  });

  it('gives way to the still after the arrival when no loop is configured', () => {
    answers({ ...PICTURED, loop: null });

    happens('arrival', 'ended');

    expect(clips()).toEqual([]);
    expect(page.querySelector('img')).not.toBeNull();
  });

  it('goes on to the loop when the arrival cannot be played, and uncovers the still when the loop cannot either', () => {
    answers(PICTURED);

    happens('arrival', 'error');
    happens('loop', 'error');

    expect(clips()).toEqual(['loop']);
    expect(page.querySelector('img')).not.toBeNull();
  });

  it('starts with the loop when no arrival is configured', () => {
    answers({ ...PICTURED, arrival: null });

    expect(clips()).toEqual(['loop']);
  });

  it('shows a reader who prefers reduced motion the still alone', () => {
    motion.turn(true);
    answers(PICTURED);

    expect(page.querySelector('img')).not.toBeNull();
    expect(clips()).toEqual([]);
  });

  it('takes the clips away once the reader turns reduced motion on', () => {
    answers(PICTURED);

    motion.turn(true);
    fixture.detectChanges();

    expect(page.querySelector('img')).not.toBeNull();
    expect(clips()).toEqual([]);
  });

  it('asks the captain to sign in, and reads no bridge until then', () => {
    http.expectOne('/api/sitrep').flush('no session', { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();

    http.expectNone('/api/bridge');
    expect(noticeTitle()).toBe('Sign in to see the sitrep');
    expect(state()).toBeUndefined();
  });

  it('says that the core is not answering in place of the state, and keeps the picture without a second arrival', () => {
    answers(PICTURED);
    happens('arrival', 'ended');
    happens('loop', 'playing');

    window.dispatchEvent(new Event('focus'));
    http.expectOne('/api/sitrep').error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(noticeTitle()).toBe('My core is not answering');
    expect(state()).toBeUndefined();
    expect(clips()).toEqual(['loop']);

    StubEventSource.latest.onopen?.();
    answers({ ...PICTURED, visor: 'working' });
    expect(state()).toBe('Work is under way');
    expect(clips()).toEqual(['loop']);
  });

  it('notices by itself that the core went away, and asks no more until the stream is back', () => {
    vi.useFakeTimers();
    StubEventSource.latest.onopen?.();
    http.match('/api/sitrep').forEach((request) => request.flush(sitrepFixture()));
    fixture.detectChanges();
    http.match('/api/bridge').forEach((request) => request.flush(BARE));
    fixture.detectChanges();
    vi.advanceTimersByTime(10_000);
    http.expectNone('/api/sitrep');

    StubEventSource.latest.onerror?.();
    fixture.detectChanges();
    vi.advanceTimersByTime(3_000);
    http.expectOne('/api/sitrep').error(new ProgressEvent('error'));
    fixture.detectChanges();

    expect(noticeTitle()).toBe('My core is not answering');
    expect(state()).toBeUndefined();
    vi.advanceTimersByTime(10_000);
    http.expectNone('/api/sitrep');
  });

  it('says that it could not read the bridge in place of an old state, until the next read succeeds', () => {
    answers(BARE);

    StubEventSource.latest.changed();
    http.expectOne('/api/sitrep').flush(sitrepFixture());
    fixture.detectChanges();
    http.expectOne('/api/bridge').flush('refused', { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(noticeTitle()).toBe('I could not read my bridge');
    expect(state()).toBeUndefined();

    StubEventSource.latest.changed();
    answers(BARE);
    expect(state()).toBe('All is quiet');
    expect(noticeTitle()).toBeUndefined();
  });

  function answers(bridge: Bridge): void {
    http.expectOne('/api/sitrep').flush(sitrepFixture());
    fixture.detectChanges();
    http.expectOne('/api/bridge').flush(bridge);
    fixture.detectChanges();
  }

  function state(): string | undefined {
    return page.querySelector('.sr-bridge__state')?.textContent;
  }

  function noticeTitle(): string | undefined {
    return page.querySelector('.sr-notice__title')?.textContent;
  }

  function clips(): (string | undefined)[] {
    return Array.from(page.querySelectorAll('video')).map((video) => video.dataset['clip']);
  }

  function clip(name: string): HTMLVideoElement {
    return page.querySelector<HTMLVideoElement>(`video[data-clip="${name}"]`)!;
  }

  function happens(name: string, event: string): void {
    clip(name).dispatchEvent(new Event(event));
    fixture.detectChanges();
  }
});
