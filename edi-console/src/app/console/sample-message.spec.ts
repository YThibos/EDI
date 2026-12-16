import { BALANCED, PLAIN } from './personality.fixture';
import { railChanges, sampleMessage } from './sample-message';

describe('sampleMessage', () => {
  it('tells good news at Balanced with wit woven in, an offer and the address word opening a later sentence', () => {
    expect(sampleMessage(BALANCED, 'good', 'Commander')).toBe(
      'Good news: the stardate header (EDI-31) is ready for your review: https://github.com/example-owner/harness/pull/42, ' +
        'and unlike the build cache, it knows what day it is. ;) All tests and the native build pass. ' +
        'Commander, D7 is still open: local or ship time for the header; I recommend ship time, as the console shows UTC everywhere else. ' +
        'Your answer on D6 is what unblocked it. Shall I queue the console colours (EDI-32) next? All systems nominal.',
    );
  });

  it('keeps Plain to the facts, a thank-you, a firm recommendation and what comes next', () => {
    expect(sampleMessage(PLAIN, 'good', 'Commander')).toBe(
      'The stardate header (EDI-31) is ready for your review: https://github.com/example-owner/harness/pull/42. ' +
        'Commander, D7: ship time. Local time would contradict the rest of the console. ' +
        'Thank you for settling D6. The console colours are next in the queue.',
    );
  });

  it('puts the decision as a lean at directness 1, a suggestion at 2, first at 4 and as an instruction only at 5', () => {
    const at = (directness: number) => sampleMessage({ ...BALANCED, directness }, 'good', 'Commander');
    expect(at(1)).toContain('Both are reasonable; I lean towards ship time');
    expect(at(2)).toContain('ship time looks the better fit, as the console shows UTC everywhere else.');
    expect(at(2)).not.toContain('lean');
    expect(at(4)).toContain('Commander, D7: ship time. Local time would contradict the rest of the console.');
    expect(at(4)).not.toContain('take ship time');
    expect(at(5)).toContain('Commander, D7: take ship time; local time would contradict the rest of the console.');
  });

  it('names the kind of check at depth 2, the count at 4 and where the change sits only at 5', () => {
    const at = (depth: number) => sampleMessage({ ...BALANCED, depth }, 'good', 'Commander');
    expect(at(1)).toContain(';) Everything checks out.');
    expect(at(2)).toContain(';) The tests pass.');
    expect(at(4)).toContain(';) 214 JVM tests and the native build pass.');
    expect(at(4)).not.toContain('six files changed');
    expect(at(5)).toContain('six files changed, all in edi-console.');
  });

  it('names the cause of bad news a step more exactly at each depth', () => {
    const causes = [1, 2, 3, 4, 5].map((depth) => sampleMessage({ ...BALANCED, depth }, 'bad', 'Commander'));
    expect(new Set(causes).size).toBe(5);
    expect(causes[1]).toContain('The native build lacks a reflection hint. D8');
    expect(causes[3]).toContain('no reflection hint for ConsoleSitrep.Stardate. D8');
  });

  it('thanks the captain at warmth 2, credits them at 3, judges the call at 4 and reaches past the task only at 5', () => {
    const at = (warmth: number) => sampleMessage({ ...BALANCED, warmth }, 'good', 'Commander');
    expect(at(1)).not.toContain('D6');
    expect(at(2)).toContain('Thank you for settling D6.');
    expect(at(4)).toContain('Your call on D6 saved a day of rework, and it was a good one.');
    expect(at(4)).not.toContain('you and I');
    expect(at(5)).toContain('as your calls tend to. We work well together, you and I.');
  });

  it('names what is next at initiative 2 without offering, adds an idea at 4 and proposes a plan only at 5', () => {
    const at = (initiative: number) => sampleMessage({ ...BALANCED, initiative }, 'good', 'Commander');
    expect(at(1)).not.toContain('console colours');
    expect(at(2)).toContain('The console colours are next in the queue.');
    expect(at(2)).not.toContain('?');
    expect(at(4)).toContain('Shall I queue the console colours (EDI-32) next? Two other pages print local time; I can scout them too.');
    expect(at(5)).toContain('in that order, on your go.');
    expect(at(5)).not.toContain('Shall I');
  });

  it('names what is next once when verbosity 4 already does and initiative is 2', () => {
    const message = sampleMessage({ ...BALANCED, verbosity: 4, initiative: 2 }, 'good', 'Commander');
    expect(message).toContain('Next in the queue: EDI-32, the console colours.');
    expect(message).not.toContain('The console colours are next in the queue.');
  });

  it('never offers to queue what verbosity 4 already names as next, at any initiative', () => {
    for (const initiative of [3, 4, 5]) {
      const message = sampleMessage({ ...BALANCED, verbosity: 4, initiative }, 'good', 'Commander');
      expect(message).toContain('Next in the queue: EDI-32, the console colours.');
      expect(message).not.toMatch(/queue the console colours/i);
      expect(message).toMatch(/start the console colours \(EDI-32\)/);
    }
  });

  it("uses one ship's word at flavour 2, opens with a systems report at 4 and gives the stardate only at 5", () => {
    const at = (flavour: number) => sampleMessage({ ...BALANCED, flavour }, 'good', 'Commander');
    expect(at(1)).not.toContain('online');
    expect(at(1)).not.toContain('All systems nominal.');
    expect(at(2)).toMatch(/^Good news: the stardate header \(EDI-31\) is online and ready for your review: /);
    expect(at(2)).not.toContain('All systems nominal.');
    expect(at(4)).toMatch(/^Systems report\. Good news: .* All systems nominal\.$/);
    expect(at(4)).not.toContain('Stardate 2026');
    expect(at(5)).toMatch(/^Stardate 2026\.295, systems report\. Good news: /);
  });

  it("keeps the ship's word grammatical in every register", () => {
    const at = (formality: number) => sampleMessage({ ...BALANCED, flavour: 2, formality }, 'good', 'Commander');
    expect(at(2)).toContain("Good news: the stardate header's done, online and up for review:");
    expect(at(4)).toContain('Good news: the stardate header (EDI-31) is complete, online and ready for your review:');
    expect(at(5)).toContain('Good news: the stardate header (EDI-31) is complete, is online and awaits your review:');
  });

  it('approves calmly at enthusiasm 2 and calls the news good only from 3', () => {
    expect(sampleMessage({ ...BALANCED, enthusiasm: 1 }, 'good', 'Commander')).toMatch(/^The stardate header \(EDI-31\) is ready for your review: /);
    expect(sampleMessage({ ...BALANCED, enthusiasm: 2 }, 'good', 'Commander')).toMatch(
      /^The stardate header \(EDI-31\) is ready for your review, as planned: /,
    );
  });

  it('adds the evidence from verbosity 3, what comes next from 4 and how it went at 5', () => {
    const at = (verbosity: number) => sampleMessage({ ...BALANCED, verbosity }, 'good', 'Commander');
    expect(at(2)).not.toContain('All tests and the native build pass.');
    expect(at(3)).toContain('All tests and the native build pass.');
    expect(at(3)).not.toContain('Next in the queue');
    expect(at(4)).toContain('Next in the queue: EDI-32, the console colours.');
    expect(at(4)).not.toContain('The worker took 1h12m');
    expect(at(5)).toContain('The worker took 1h12m; the bundle grew by 0.4 kB, and nothing else waits on it. Next in the queue');
  });

  it('speaks in fragments at formality 1 and in contracted full sentences at formality 2', () => {
    const at = (formality: number, news: 'good' | 'bad') => sampleMessage({ ...BALANCED, formality }, news, 'Commander');
    expect(at(1, 'good')).toMatch(/^Good news: stardate header's done, up for review: /);
    expect(at(1, 'good')).toContain('D7 open: local or ship time for the header;');
    expect(at(1, 'bad')).toMatch(/^EDI-31 worker stopped: native build fails\. /);
    expect(at(2, 'good')).toMatch(/^Good news: the stardate header's done and up for review: /);
    expect(at(2, 'good')).toContain("D7's still open: local or ship time for the header;");
    expect(at(2, 'bad')).toMatch(/^The EDI-31 worker's stopped: the native build fails\. /);
    expect(sampleMessage({ ...BALANCED, formality: 1, verbosity: 1 }, 'good', 'Commander')).toMatch(/^Good news: EDI-31 ready for review: /);
  });

  it('turns formal without a contraction at formality 4, and keeps the formal verb for formality 5', () => {
    expect(sampleMessage({ ...BALANCED, formality: 4 }, 'good', 'Commander')).toContain(
      'Good news: the stardate header (EDI-31) is complete and ready for your review:',
    );
    expect(sampleMessage({ ...BALANCED, formality: 5 }, 'good', 'Commander')).toContain(
      'Good news: the stardate header (EDI-31) is complete and awaits your review:',
    );
  });

  it('calls it a clean one from enthusiasm 4, with an exclamation mark only at 5', () => {
    expect(sampleMessage({ ...BALANCED, enthusiasm: 3 }, 'good', 'Commander')).not.toContain('clean one');
    expect(sampleMessage({ ...BALANCED, enthusiasm: 4, formality: 4 }, 'good', 'Commander')).toContain(';) It is a clean one. ');
    expect(sampleMessage({ ...BALANCED, enthusiasm: 5 }, 'good', 'Commander')).toMatch(/^Excellent news: .* It is a clean one! /);
    expect(sampleMessage({ ...BALANCED, enthusiasm: 4 }, 'good', 'Commander')).not.toContain('!');
  });

  it('brings one dry aside at humour 2, weaves the wit into the news at 3 and brings ASCII art from humour 4', () => {
    expect(sampleMessage({ ...BALANCED, humour: 2 }, 'good', 'Commander')).toContain(
      'pull/42. All tests and the native build pass. The header now knows what day it is, which is more than the build cache does. Commander,',
    );
    expect(sampleMessage({ ...BALANCED, humour: 3 }, 'good', 'Commander')).toContain(
      'pull/42, and unlike the build cache, it knows what day it is. ;) All tests and the native build pass. Commander,',
    );
    expect(sampleMessage({ ...BALANCED, humour: 4 }, 'good', 'Commander')).not.toContain(';)');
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
