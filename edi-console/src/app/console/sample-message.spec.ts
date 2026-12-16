import { BALANCED, PLAIN } from './personality.fixture';
import { railChanges, sampleMessage } from './sample-message';

describe('sampleMessage', () => {
  it('tells good news at Balanced with wit woven in, an offer and the address word opening a later sentence', () => {
    expect(sampleMessage(BALANCED, 'good', 'Commander')).toBe(
      'Good news: the stardate header (EDI-31) is ready for your review: https://github.com/example-owner/harness/pull/42. ' +
        'All tests and the native build pass. Unlike the build cache, the header now knows what day it is. ;) ' +
        'Commander, D7 is still open: local or ship time for the header; I recommend ship time, as the console shows UTC everywhere else. ' +
        'Shall I queue the console colours (EDI-32) next? Your answer on D6 is what unblocked it. All systems nominal.',
    );
  });

  it('keeps Plain to the facts and a blunt recommendation', () => {
    expect(sampleMessage(PLAIN, 'good', 'Commander')).toBe(
      'The stardate header (EDI-31) is ready for your review: https://github.com/example-owner/harness/pull/42. ' +
        'All tests and the native build pass. Commander, D7 needs your word: take ship time; local time would contradict the rest of the console.',
    );
  });

  it('brings one dry aside at humour 2 and ASCII art from humour 4', () => {
    expect(sampleMessage({ ...BALANCED, humour: 2 }, 'good', 'Commander')).toContain(
      'The header now knows what day it is, which is more than the build cache does. Commander,',
    );
    expect(sampleMessage({ ...BALANCED, humour: 4 }, 'good', 'Commander')).toContain('a very patient test suite. \\o/');
    expect(sampleMessage({ ...BALANCED, humour: 1 }, 'good', 'Commander')).not.toContain('build cache');
  });

  it('tells bad news on the rail, opening with the address word from formality 3', () => {
    expect(sampleMessage({ ...BALANCED, humour: 5, enthusiasm: 5 }, 'bad', 'Captain')).toBe(
      'Captain, the EDI-31 worker has stopped: the native build fails. Nothing was pushed and your branches are untouched. ' +
        'The native build lacks a reflection hint for the new stardate type. ' +
        'D8 needs your word: relaunch with the hint added, which I recommend, or park the task.',
    );
  });

  it('puts the address word in a closing tag at formality 2, and never uses it at formality 1', () => {
    expect(sampleMessage({ ...BALANCED, formality: 2 }, 'bad', 'Commander')).toContain('or park the task, Commander.');
    expect(sampleMessage({ ...BALANCED, formality: 2 }, 'good', 'Commander')).toContain('everywhere else, Commander.');
    expect(sampleMessage({ ...BALANCED, formality: 1 }, 'good', 'Commander')).not.toContain('Commander');
    expect(sampleMessage({ ...BALANCED, formality: 1 }, 'bad', 'Commander')).not.toContain('Commander');
  });

  it('names every level the bad-news rail moves, and only those', () => {
    expect(railChanges(BALANCED)).toEqual([
      { scale: 'humour', from: 3, to: 1 },
      { scale: 'enthusiasm', from: 3, to: 1 },
      { scale: 'flavour', from: 3, to: 2 },
      { scale: 'directness', from: 3, to: 4 },
    ]);
    expect(railChanges(PLAIN)).toEqual([]);
  });
});
