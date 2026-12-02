import { toneOf } from './tone';

describe('toneOf', () => {
  it('marks a stage that waits on the captain amber', () => {
    expect(toneOf('delivered')).toBe('warn');
    expect(toneOf('ready')).toBe('warn');
  });

  it('marks a merged, landed or retired task green', () => {
    expect(toneOf('merged')).toBe('online');
    expect(toneOf('landed')).toBe('online');
    expect(toneOf('retired')).toBe('online');
  });

  it('marks a task in changes red, as trouble that holds the merge', () => {
    expect(toneOf('changing')).toBe('danger');
  });

  it('marks a scout whose report is ready green and a merge that did not land red', () => {
    expect(toneOf('report ready')).toBe('online');
    expect(toneOf('not landed')).toBe('danger');
  });

  it('marks a dropped task neutral', () => {
    expect(toneOf('dropped')).toBe('neutral');
  });
});
