package io.github.ythibos.edi.domain.task;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.publish.EdiVocabulary;
import io.github.ythibos.edi.domain.publish.TextFinding;
import io.github.ythibos.edi.domain.rule.Rule;

public final class TitleVocabulary {

    private static final String THE_TITLE = "the title";

    private TitleVocabulary() {
    }

    public static void requirePlain(String title) {
        foundIn(title).ifPresent(found -> {
            throw new Refusal(Rule.TRACKER_TEXT_CLEAN, "A task's title becomes the comment of the worklogs booked on its ticket, so it carries no internal"
                    + " vocabulary: " + found + ".");
        });
    }

    public static Optional<String> foundIn(String title) {
        List<TextFinding> findings = EdiVocabulary.findIn(THE_TITLE, title);
        return findings.isEmpty() ? Optional.empty() : Optional.of(findings.stream().map(TextFinding::toString).collect(Collectors.joining("; ")));
    }
}
