package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

public record AsksOfTheCaptain(DeliveryNote note, WalkThroughLimit limit) {

    public static final int MOST_WORDS = 2;

    public List<String> gaps() {
        List<String> gaps = new ArrayList<>();
        nothingProven().ifPresent(gaps::add);
        walkThroughTooLong().ifPresent(gaps::add);
        tooManyWords().ifPresent(gaps::add);
        gaps.addAll(wordsNotAskedInFull());
        return gaps;
    }

    private Optional<String> nothingProven() {
        if (looks() == 0 || !note.provenBeforeLanding().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of("the note asks for the captain's eyes and lists nothing under `## " + DeliveryNote.PROVEN_HEADING
                + "`, so list there what you proved before the done and how, one line each, as in"
                + " \"- The berth is refused twice with 409 - `BerthIntegrationTest` - green in the request's CI run\"");
    }

    private Optional<String> walkThroughTooLong() {
        if (looks() <= limit.stops()) {
            return Optional.empty();
        }
        return Optional.of("the ticket's walk-through would hold " + looks() + " looks, and it holds " + limit.stops()
                + " at most, so join the looks at one screen into one step and prove before the done what a test can answer;"
                + " when each of them still needs the captain's eyes, ask with `edi status needs-decision` for a higher `walkThrough.mostStops`");
    }

    private Optional<String> tooManyWords() {
        int words = countOf(StepKind.WORD);
        if (words <= MOST_WORDS) {
            return Optional.empty();
        }
        return Optional.of("the note asks for the captain's word " + words + " times, and a merge asks for it " + MOST_WORDS
                + " times at most, so join into one step what one word covers, as in"
                + " \"Word (server): Make the folder for the tide files on the test server and name it in the application's settings.\"");
    }

    private List<String> wordsNotAskedInFull() {
        List<WrittenStep> steps = note.stepsAfterLanding();
        return IntStream.range(0, steps.size())
                .filter(index -> steps.get(index).kind().asksForTheCaptainsWord())
                .mapToObj(index -> new AskedAct(steps.get(index)).gap(index + 1))
                .flatMap(Optional::stream)
                .toList();
    }

    private int looks() {
        return countOf(StepKind.LOOK);
    }

    private int countOf(StepKind kind) {
        return (int) note.stepsAfterLanding().stream().filter(step -> step.kind() == kind).count();
    }
}
