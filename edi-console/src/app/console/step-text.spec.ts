import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { StepPiece } from './sitrep';
import { StepText } from './step-text';

function piece(kind: StepPiece['kind'], text: string, more: Partial<StepPiece> = {}): StepPiece {
  return { kind, text, href: null, anchor: null, address: null, ...more };
}

describe('StepText', () => {
  let fixture: ComponentFixture<StepText>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(StepText);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('draws the prose and the code of a step as written', async () => {
    const step = await drawn([piece('text', 'Do: Run '), piece('code', 'edi up'), piece('text', ' on the desktop.')]);

    expect(step.textContent).toBe('Do: Run edi up on the desktop.');
    expect(step.querySelector('code')?.textContent).toBe('edi up');
    expect(step.querySelector('button')).toBeNull();
  });

  it('opens a link to a heading of its note on the note tab of the task at that heading', async () => {
    const step = await drawn([piece('text', 'Test: Check '), piece('heading', 'the list', { href: '/task/fit-lamp/report', anchor: 'the-lamps' })]);

    const link = step.querySelector('a');
    expect(link?.textContent).toBe('the list');
    expect(link?.getAttribute('href')).toBe('/task/fit-lamp/report#the-lamps');
    expect(link?.getAttribute('target')).toBeNull();
  });

  it('opens a file of the repository on the forge at the merged commit in a new tab', async () => {
    const forge = 'https://forge.example.org/team/harness/-/blob/3333/docs/lamps.md';
    const step = await drawn([piece('link', 'the fitting guide', { href: forge })]);

    const link = step.querySelector('a');
    expect(link?.getAttribute('href')).toBe(forge);
    expect(link?.getAttribute('target')).toBe('_blank');
    expect(link?.getAttribute('rel')).toBe('noopener');
  });

  it('opens a file of the task directory from the console', async () => {
    const step = await drawn([piece('link', 'the board', { href: '/api/tasks/fit-lamp/files/round%202/board.html' })]);

    expect(step.querySelector('a')?.getAttribute('href')).toBe('/api/tasks/fit-lamp/files/round%202/board.html');
  });

  it('shows a path elsewhere on the machine as code with a button that copies its address', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { clipboard: { writeText } });
    const address = 'file://wsl.localhost/Lantern%20OS/srv/maps/cave.png';
    const step = await drawn([piece('text', 'Do: Keep '), piece('path', '/srv/maps/cave.png', { address }), piece('text', ' safe.')]);

    expect(step.querySelector('a')).toBeNull();
    expect(step.querySelector('code')?.textContent).toBe('/srv/maps/cave.png');
    const copy = step.querySelector<HTMLButtonElement>('button.sr-step-text__copy');
    expect(copy?.textContent).toBe('copy as address');

    copy?.click();
    await fixture.whenStable();

    expect(writeText).toHaveBeenCalledWith(address);
    expect(copy?.textContent).toBe('copied');
  });

  it('shows the address to copy by hand when the browser refuses the copy', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockRejectedValue(new Error('denied')) } });
    const step = await drawn([piece('path', '/srv/maps/cave.png', { address: 'file:///srv/maps/cave.png' })]);

    step.querySelector<HTMLButtonElement>('button')?.click();
    await fixture.whenStable();

    expect(step.querySelector('[role="alert"]')?.textContent).toContain('file:///srv/maps/cave.png');
  });

  async function drawn(pieces: StepPiece[]): Promise<HTMLElement> {
    fixture.componentRef.setInput('pieces', pieces);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }
});
