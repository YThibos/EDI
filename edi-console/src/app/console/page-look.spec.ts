import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { PageLook } from './page-look';

describe('PageLook', () => {
  let http: HttpTestingController;
  let visibility: DocumentVisibilityState;

  beforeEach(() => {
    visibility = 'visible';
    vi.spyOn(document, 'visibilityState', 'get').mockImplementation(() => visibility);
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), PageLook] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('tells the core the captain looked as soon as the page is open in view', () => {
    TestBed.inject(PageLook);

    const look = http.expectOne('/api/captains-look');

    expect(look.request.method).toBe('POST');
    expect(look.request.headers.get('X-EDI-Console')).toBe('1');
  });

  it('tells the core again when the window regains focus and when the tab comes back into view', () => {
    TestBed.inject(PageLook);
    http.expectOne('/api/captains-look');

    window.dispatchEvent(new Event('focus'));
    http.expectOne('/api/captains-look');
    document.dispatchEvent(new Event('visibilitychange'));
    http.expectOne('/api/captains-look');
  });

  it('says nothing while the page is hidden', () => {
    visibility = 'hidden';
    TestBed.inject(PageLook);

    document.dispatchEvent(new Event('visibilitychange'));

    http.expectNone('/api/captains-look');
  });

  it('goes on quietly when the core refuses the look', () => {
    TestBed.inject(PageLook);

    http.expectOne('/api/captains-look').flush('This call needs a console session.', { status: 401, statusText: 'Unauthorized' });
  });
});
