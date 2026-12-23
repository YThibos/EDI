import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { EVENT_SOURCES } from '../console/fleet-stream';
import { sitrepFixture } from '../console/sitrep.fixture';
import { Fleet } from './fleet';
import { FleetView } from './fleet-view';
import { fleetFixture, workerFixture } from './fleet.fixture';

class StubEventSource {
  static latest: StubEventSource;
  onopen: (() => void) | null = null;
  onerror: (() => void) | null = null;

  constructor() {
    StubEventSource.latest = this;
  }

  addEventListener(): void {
    return;
  }

  close(): void {
    return;
  }
}

describe('FleetView', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<FleetView>;
  let page: HTMLElement;
  let visibility: DocumentVisibilityState;

  beforeEach(() => {
    vi.useFakeTimers();
    visibility = 'visible';
    vi.spyOn(document, 'visibilityState', 'get').mockImplementation(() => visibility);
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: EVENT_SOURCES, useValue: () => new StubEventSource() }],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(FleetView);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture.destroy();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('shows a tile for each worker once the captain is signed in, and reads the fleet again every five seconds', () => {
    http.expectNone('/api/fleet');
    signIn();
    reads(fleetFixture({ workers: [workerFixture(), workerFixture({ worker: 'tune-horn#2', task: 'tune-horn' })] }));

    expect(page.querySelectorAll('app-worker-tile')).toHaveLength(2);
    expect(page.querySelector('.sr-sign__no')?.textContent).toBe('2');

    vi.advanceTimersByTime(4_999);
    http.expectNone('/api/fleet');
    vi.advanceTimersByTime(1);
    http.expectOne('/api/fleet').flush(fleetFixture());
    fixture.detectChanges();

    expect(page.querySelectorAll('app-worker-tile')).toHaveLength(1);
  });

  it('reads nothing while the page is hidden, and at once when it comes back into view', () => {
    signIn();
    reads(fleetFixture());

    visibility = 'hidden';
    vi.advanceTimersByTime(20_000);
    http.expectNone('/api/fleet');
    visibility = 'visible';
    document.dispatchEvent(new Event('visibilitychange'));

    http.expectOne('/api/fleet').flush(fleetFixture());
  });

  it('says that no worker serves a task', () => {
    signIn();
    reads(fleetFixture({ workers: [] }));

    expect(page.querySelector('.sr-empty')?.textContent).toBe('No worker serves a task now.');
  });

  it('says that the core is not answering in place of the fleet it read before, and shows the fleet again when the core is back', () => {
    signIn();
    reads(fleetFixture());

    vi.advanceTimersByTime(5_000);
    http.expectOne('/api/fleet').error(new ProgressEvent('error'));
    http.expectOne('/api/sitrep').error(new ProgressEvent('error'));
    fixture.detectChanges();

    expect(page.querySelector('.sr-notice__title')?.textContent).toBe('My core is not answering');
    expect(page.querySelector('app-health-strip')).toBeNull();
    vi.advanceTimersByTime(20_000);
    http.expectNone('/api/fleet');

    StubEventSource.latest.onopen?.();
    signIn();
    reads(fleetFixture());

    expect(page.querySelector('app-health-strip')).not.toBeNull();
  });

  it('says that it could not read the fleet while the sitrep still answers, until the next read succeeds', () => {
    signIn();
    reads(fleetFixture());

    vi.advanceTimersByTime(5_000);
    http.expectOne('/api/fleet').flush('tmux failed', { status: 500, statusText: 'Internal Server Error' });
    http.expectOne('/api/sitrep').flush(sitrepFixture());
    fixture.detectChanges();

    expect(page.querySelector('.sr-notice__title')?.textContent).toBe('I could not read my fleet');
    expect(page.querySelector('app-health-strip')).toBeNull();

    vi.advanceTimersByTime(5_000);
    reads(fleetFixture());

    expect(page.querySelector('.sr-notice')).toBeNull();
    expect(page.querySelector('app-health-strip')).not.toBeNull();
  });

  it('shows no fleet from before the core went away until it has read the fleet again', () => {
    signIn();
    reads(fleetFixture());

    window.dispatchEvent(new Event('focus'));
    http.expectOne('/api/sitrep').error(new ProgressEvent('error'));
    fixture.detectChanges();
    StubEventSource.latest.onopen?.();
    signIn();

    expect(page.querySelector('app-health-strip')).toBeNull();
    expect(page.querySelector('.sr-notice')).toBeNull();
    reads(fleetFixture());
    expect(page.querySelector('app-health-strip')).not.toBeNull();
  });

  it('has no control that reaches a worker', () => {
    signIn();
    reads(fleetFixture());

    expect(page.querySelectorAll('main input, main textarea, main button, main form')).toHaveLength(0);
  });

  function signIn(): void {
    http.expectOne('/api/sitrep').flush(sitrepFixture());
    fixture.detectChanges();
    vi.advanceTimersByTime(0);
  }

  function reads(fleet: Fleet): void {
    http.expectOne('/api/fleet').flush(fleet);
    fixture.detectChanges();
  }
});
