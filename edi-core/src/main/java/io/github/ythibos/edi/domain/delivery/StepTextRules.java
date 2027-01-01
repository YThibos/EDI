package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class StepTextRules {

    private static final int FEWEST_WORDS = 4;
    private static final Pattern LINK_INTO_THE_NOTE = Pattern.compile("\\[[^\\]]*]\\(#([^)\\s]*)\\)");
    private static final Pattern POINTER = Pattern.compile("\\b(?:above|below|earlier|previous|the\\s+following|that\\s+directory|this\\s+directory)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DOCUMENT_PATH = Pattern.compile("[\\w~./-]*\\w\\.(?:md|html|pdf|png|txt|json)(?![\\w-])", Pattern.CASE_INSENSITIVE);
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern A_LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{N}]");

    private StepTextRules() {
    }

    public static List<StepGap> gapsIn(DeliveryNote note, List<StepAfterLanding> openBeside, List<StepAfterLanding> openStops) {
        List<WrittenStep> steps = note.stepsAfterLanding();
        return IntStream.range(0, steps.size())
                .mapToObj(index -> gapsOf(index + 1, steps.get(index), steps.subList(0, index), note.headingAnchors(), openBeside, openStops))
                .flatMap(List::stream)
                .toList();
    }

    private static List<StepGap> gapsOf(int number, WrittenStep step, List<WrittenStep> earlier, List<String> anchors, List<StepAfterLanding> openBeside,
            List<StepAfterLanding> openStops) {
        List<StepGap> gaps = new ArrayList<>();
        gaps.addAll(StepNeedRules.gapsOf(number, step));
        if (!keepsAStop(step, openStops)) {
            gaps.addAll(gapsOfItsOwnWords(number, step, anchors));
        }
        repeatedInTheNote(number, step, earlier).ifPresent(gaps::add);
        repeatedOnTheList(number, step, openBeside).ifPresent(gaps::add);
        return gaps;
    }

    private static boolean keepsAStop(WrittenStep step, List<StepAfterLanding> openStops) {
        return openStops.stream().anyMatch(stop -> stop.isKeptBy(step));
    }

    private static List<StepGap> gapsOfItsOwnWords(int number, WrittenStep step, List<String> anchors) {
        return Stream.of(pointersElsewhere(number, step), tooFewWords(number, step), documentPaths(number, step), linksToMissingHeadings(number, step, anchors))
                .flatMap(Optional::stream)
                .toList();
    }

    private static Optional<StepGap> pointersElsewhere(int number, WrittenStep step) {
        List<String> pointers = foundIn(POINTER, proseOf(step.wholeText()));
        return pointers.isEmpty() ? Optional.empty() : Optional.of(new StepGap(number, "points elsewhere with " + quoted(pointers),
                "name in the step itself what it points at, or link to it with a link that opens,"
                        + " as in \"Word (server): Restart the gateway on the test server so it loads the new mapping.\""));
    }

    private static Optional<StepGap> tooFewWords(int number, WrittenStep step) {
        if (step.kind() == StepKind.CHECK || wordsIn(proseOf(step.text())) >= FEWEST_WORDS) {
            return Optional.empty();
        }
        return Optional.of(new StepGap(number, "has fewer than " + FEWEST_WORDS + " words outside code spans and links",
                "say the act in a sentence, with the folder or file it works on as a code span,"
                        + " as in \"Look (reads): Review the new wording in `config/notices.yml` before the next release.\""));
    }

    private static Optional<StepGap> documentPaths(int number, WrittenStep step) {
        List<String> paths = foundIn(DOCUMENT_PATH, proseOf(step.wholeText()));
        return paths.isEmpty() ? Optional.empty() : Optional.of(new StepGap(number, "names " + quoted(paths) + " outside a link",
                "link to the document with a link that opens, as in \"Look (reads): Read [the notice](https://example.org/notice) before it is sent.\","
                        + " or put the path in a code span when the act works on it, as in \"Word (deletion): Delete `cache/old-index.json` on the test server.\""));
    }

    private static Optional<StepGap> linksToMissingHeadings(int number, WrittenStep step, List<String> anchors) {
        List<String> missing = anchorsLinkedIn(step.wholeText()).stream().filter(anchor -> !anchors.contains(anchor)).toList();
        return missing.isEmpty() ? Optional.empty() : Optional.of(new StepGap(number,
                "links to " + quoted(linksTo(missing)) + ", which no heading of this note has",
                "link to one of the note's headings, " + String.join(", ", quotedEach(linksTo(anchors)))
                        + ", or say in the step itself what the link points at"));
    }

    private static Optional<StepGap> repeatedInTheNote(int number, WrittenStep step, List<WrittenStep> earlier) {
        return IntStream.range(0, earlier.size())
                .filter(index -> earlier.get(index).asksTheSameAs(step))
                .mapToObj(index -> new StepGap(number, "repeats step " + (index + 1), "drop it, since step " + (index + 1) + " asks it already"))
                .findFirst();
    }

    private static Optional<StepGap> repeatedOnTheList(int number, WrittenStep step, List<StepAfterLanding> openBeside) {
        return openBeside.stream()
                .filter(open -> open.written().asksTheSameAs(step))
                .map(open -> new StepGap(number, "repeats the open step `" + open.call() + "` of another ship of its ticket, or on an evergreen key another task on that key",
                        "drop it, since that step stays open until it is ticked"))
                .findFirst();
    }

    private static List<String> foundIn(Pattern pattern, String text) {
        return pattern.matcher(text).results().map(MatchResult::group).distinct().toList();
    }

    private static String proseOf(String text) {
        return Links.removedFrom(CodeSpans.removedFrom(text));
    }

    private static String quoted(List<String> found) {
        return String.join(" and ", quotedEach(found));
    }

    private static List<String> quotedEach(List<String> found) {
        return found.stream().map(CodeSpans::around).toList();
    }

    private static long wordsIn(String prose) {
        return WHITESPACE.splitAsStream(prose).filter(word -> A_LETTER_OR_DIGIT.matcher(word).find()).count();
    }

    private static List<String> anchorsLinkedIn(String text) {
        return LINK_INTO_THE_NOTE.matcher(CodeSpans.removedFrom(text)).results().map(link -> link.group(1)).distinct().toList();
    }

    private static List<String> linksTo(List<String> anchors) {
        return anchors.stream().map(anchor -> "#" + anchor).toList();
    }
}
