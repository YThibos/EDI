import { Levels, Scale, shareOfTheRange } from './personality';

export type News = 'good' | 'bad';

export interface RailChange {
  scale: Scale;
  from: number;
  to: number;
}

type AddressPlace = 'message' | 'sentence' | 'closing' | null;

const DRAFT = 'https://github.com/example-owner/harness/pull/42';
const ADDRESS_SHARE_OF_FORMALITY = 0.6;
const DECISION_NEEDED_WEIGHT = 3;
const BAD_NEWS_WEIGHT = 4;
const SOMETIMES = 0.25;
const BAD_NEWS_RAIL: readonly { scale: Scale; lowest: number; highest: number }[] = [
  { scale: 'humour', lowest: 1, highest: 1 },
  { scale: 'enthusiasm', lowest: 1, highest: 1 },
  { scale: 'flavour', lowest: 1, highest: 2 },
  { scale: 'directness', lowest: 4, highest: 5 },
  { scale: 'verbosity', lowest: 2, highest: 5 },
];
const BAD_NEWS_DECISION = 'D8 needs your word: relaunch with the hint added, which I recommend, or park the task.';

export function sampleMessage(levels: Levels, news: News, address: string): string {
  return news === 'bad' ? badNews(forBadNews(levels), address) : goodNews(levels, address);
}

export function railChanges(levels: Levels): RailChange[] {
  return BAD_NEWS_RAIL.map(({ scale, lowest, highest }) => ({ scale, from: levels[scale], to: Math.min(highest, Math.max(lowest, levels[scale])) }))
    .filter((change) => change.from !== change.to);
}

function badNews(levels: Levels, address: string): string {
  const place = addressed(levels, BAD_NEWS_WEIGHT) ? placeOfTheAddress(levels, 'bad') : null;
  return sentences([
    capitalised(openingAddress(place, address) + badHeadline(levels)),
    'Nothing was pushed and your branches are untouched.',
    badCause(levels),
    levels.verbosity >= 5 ? 'The JVM tests all pass; only the native step fails, after 41 minutes of work.' : null,
    place === 'closing' ? closingTag(BAD_NEWS_DECISION, address) : BAD_NEWS_DECISION,
    levels.initiative >= 4 ? "I can add a native check to the ship's validation so this is caught earlier; say the word." : null,
    levels.warmth >= 4 ? 'The fix itself is small.' : null,
  ]);
}

function forBadNews(levels: Levels): Levels {
  const railed = { ...levels };
  for (const change of railChanges(levels)) {
    railed[change.scale] = change.to;
  }
  return railed;
}

function goodNews(levels: Levels, address: string): string {
  const place = addressed(levels, DECISION_NEEDED_WEIGHT) ? placeOfTheAddress(levels, 'good') : null;
  return (
    systemsReport(levels) +
    sentences([
      `${capitalised(openingAddress(place, address) + goodHeadline(levels))}: ${DRAFT}${closeOfTheNews(levels)}`,
      cleanOne(levels),
      levels.verbosity >= 3 ? goodEvidence(levels) : null,
      humourAside(levels),
      levels.verbosity >= 5 ? 'The worker took 1h12m; the bundle grew by 0.4 kB, and nothing else waits on it.' : null,
      nextIsNamed(levels) ? 'Next in the queue: EDI-32, the console colours.' : null,
      addressedLater(goodDecision(levels), place, address),
      creditToTheCaptain(levels),
      offerBeyondTheAsk(levels),
      levels.flavour >= 3 ? 'All systems nominal.' : null,
    ])
  );
}

function addressed(levels: Levels, weight: number): boolean {
  return 1 - Math.pow(1 - ADDRESS_SHARE_OF_FORMALITY * shareOfTheRange(levels.formality), weight) >= SOMETIMES;
}

function placeOfTheAddress(levels: Levels, news: News): AddressPlace {
  if (news === 'bad' && levels.formality >= 3) {
    return 'message';
  }
  return levels.formality >= 3 ? 'sentence' : 'closing';
}

function sentences(written: (string | null)[]): string {
  return written.filter((sentence): sentence is string => sentence !== null).join(' ');
}

function capitalised(text: string): string {
  return text.charAt(0).toUpperCase() + text.slice(1);
}

function openingAddress(place: AddressPlace, address: string): string {
  return place === 'message' ? `${address}, ` : '';
}

function badHeadline(levels: Levels): string {
  if (levels.formality <= 1) {
    return 'EDI-31 worker stopped: native build fails.';
  }
  return levels.formality <= 2 ? "the EDI-31 worker's stopped: the native build fails." : 'the EDI-31 worker has stopped: the native build fails.';
}

function badCause(levels: Levels): string {
  return atLevel(levels.depth, {
    1: 'A setting the native build needs is missing.',
    2: 'The native build lacks a reflection hint.',
    3: 'The native build lacks a reflection hint for the new stardate type.',
    4: './mvnw -Pnative verify fails: no reflection hint for ConsoleSitrep.Stardate.',
    5: './mvnw -Pnative verify fails: no reflection hint for ConsoleSitrep.Stardate, which SitrepConsolePresenter now returns.',
  });
}

function atLevel<T>(level: number, wording: Readonly<Record<number, T>>): T {
  return wording[level];
}

function closingTag(sentence: string, address: string): string {
  return sentence.replace(/\.$/, `, ${address}.`);
}

function systemsReport(levels: Levels): string {
  if (levels.flavour >= 5) {
    return 'Stardate 2026.295, systems report. ';
  }
  return levels.flavour >= 4 ? 'Systems report. ' : '';
}

function goodHeadline(levels: Levels): string {
  return goodNewsFrame(levels) + readyForReview(levels) + calmApproval(levels);
}

function goodNewsFrame(levels: Levels): string {
  if (levels.enthusiasm >= 5) {
    return 'excellent news: ';
  }
  return levels.enthusiasm >= 3 ? 'good news: ' : '';
}

function readyForReview(levels: Levels): string {
  return levels.verbosity <= 1 ? readyInOneLine(levels) : readyInFull(levels);
}

function readyInOneLine(levels: Levels): string {
  return oneLineSubject(levels.formality) + listed([...shipsWord(levels), 'ready for review']);
}

function oneLineSubject(formality: number): string {
  if (formality <= 1) {
    return 'EDI-31 ';
  }
  return formality <= 2 ? "EDI-31's " : 'EDI-31 is ';
}

function readyInFull(levels: Levels): string {
  const online = shipsWord(levels);
  if (levels.formality >= 5) {
    return 'the stardate header (EDI-31) ' + listed(['is complete', ...online.map((word) => `is ${word}`), 'awaits your review']);
  }
  if (levels.formality >= 4) {
    return 'the stardate header (EDI-31) is ' + listed(['complete', ...online, 'ready for your review']);
  }
  if (levels.formality >= 3) {
    return 'the stardate header (EDI-31) is ' + listed([...online, 'ready for your review']);
  }
  return levels.formality >= 2
    ? "the stardate header's " + listed(['done', ...online, 'up for review'])
    : "stardate header's " + ['done', ...online, 'up for review'].join(', ');
}

function shipsWord(levels: Levels): string[] {
  return levels.flavour === 2 ? ['online'] : [];
}

function listed(parts: string[]): string {
  return parts.length <= 1 ? parts.join('') : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`;
}

function calmApproval(levels: Levels): string {
  return levels.enthusiasm === 2 ? ', as planned' : '';
}

function closeOfTheNews(levels: Levels): string {
  return levels.humour === 3 ? ', and unlike the build cache, it knows what day it is. ;)' : '.';
}

function cleanOne(levels: Levels): string | null {
  if (levels.enthusiasm >= 5) {
    return 'It is a clean one!';
  }
  return levels.enthusiasm >= 4 ? 'It is a clean one.' : null;
}

function goodEvidence(levels: Levels): string {
  return atLevel(levels.depth, {
    1: 'Everything checks out.',
    2: 'The tests pass.',
    3: 'All tests and the native build pass.',
    4: '214 JVM tests and the native build pass.',
    5: '214 JVM tests, ./mvnw -Pnative verify and CodeQL pass; six files changed, all in edi-console.',
  });
}

function humourAside(levels: Levels): string | null {
  if (levels.humour >= 5) {
    return 'Stardate accurate to the minute; it took a whole starship crew to tell the time once, and I sent the build cache a calendar. It has not replied. \\o/';
  }
  if (levels.humour >= 4) {
    return 'Stardate accurate to the minute; I checked it against three clocks and a very patient test suite. \\o/';
  }
  return levels.humour === 2 ? 'The header now knows what day it is, which is more than the build cache does.' : null;
}

function nextIsNamed(levels: Levels): boolean {
  return levels.verbosity >= 4;
}

function addressedLater(sentence: string, place: AddressPlace, address: string): string {
  if (place === 'sentence') {
    return `${address}, ${lowerFirstWord(sentence)}`;
  }
  return place === 'closing' ? closingTag(sentence, address) : sentence;
}

function lowerFirstWord(sentence: string): string {
  return /^[A-Z][a-z]/.test(sentence) ? sentence.charAt(0).toLowerCase() + sentence.slice(1) : sentence;
}

function goodDecision(levels: Levels): string {
  return levels.verbosity <= 1 ? decisionInOneClause(levels) : decisionWithItsReason(levels);
}

function decisionInOneClause(levels: Levels): string {
  const open = stillOpen(levels);
  return atLevel(levels.directness, {
    1: `${open}: local or ship time; I lean towards ship time.`,
    2: `${open}: local or ship time; ship time looks the better fit.`,
    3: `${open}: local or ship time; I recommend ship time.`,
    4: 'D7: ship time.',
    5: 'D7: take ship time.',
  });
}

function stillOpen(levels: Levels): string {
  if (levels.formality <= 1) {
    return 'D7 open';
  }
  return levels.formality <= 2 ? "D7's still open" : 'D7 is still open';
}

function decisionWithItsReason(levels: Levels): string {
  const open = stillOpen(levels);
  return atLevel(levels.directness, {
    1: `${open}: local or ship time for the header. Both are reasonable; I lean towards ship time, since the console shows UTC elsewhere.`,
    2: `${open}: local or ship time for the header; ship time looks the better fit, as the console shows UTC everywhere else.`,
    3: `${open}: local or ship time for the header; I recommend ship time, as the console shows UTC everywhere else.`,
    4: 'D7: ship time. Local time would contradict the rest of the console.',
    5: 'D7: take ship time; local time would contradict the rest of the console.',
  });
}

function creditToTheCaptain(levels: Levels): string | null {
  return atLevel(levels.warmth, {
    1: null,
    2: 'Thank you for settling D6.',
    3: 'Your answer on D6 is what unblocked it.',
    4: 'Your call on D6 saved a day of rework, and it was a good one.',
    5: 'Your call on D6 saved a day of rework, as your calls tend to. We work well together, you and I.',
  });
}

function offerBeyondTheAsk(levels: Levels): string | null {
  return atLevel(levels.initiative, {
    1: null,
    2: nextIsNamed(levels) ? null : 'The console colours are next in the queue.',
    3: `Shall I ${stepOnTheColours(levels)} the console colours (EDI-32) next?`,
    4: `Shall I ${stepOnTheColours(levels)} the console colours (EDI-32) next? Two other pages print local time; I can scout them too.`,
    5: `I can ${stepOnTheColours(levels)} the console colours (EDI-32), scout the two pages that print local time and draft their specs, in that order, on your go.`,
  });
}

function stepOnTheColours(levels: Levels): string {
  return nextIsNamed(levels) ? 'start' : 'queue';
}
