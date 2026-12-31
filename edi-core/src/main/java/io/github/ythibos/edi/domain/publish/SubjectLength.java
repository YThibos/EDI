package io.github.ythibos.edi.domain.publish;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class SubjectLength {

    public static final int BOUND = 200;
    public static final String ADVICE = "put the report in the commit body after a blank line";

    private SubjectLength() {
    }

    public static List<PublishFinding> findIn(OutgoingChanges changes) {
        return changes.commits().stream().flatMap(SubjectLength::findingIn).toList();
    }

    private static Stream<PublishFinding> findingIn(OutgoingCommit commit) {
        return overlongSubjectLengthOf(commit.message())
                .map(length -> PublishFinding.onCommit(PublishRule.SUBJECT_LENGTH, "subject", commit.id(), reasonFor(length)))
                .stream();
    }

    private static Optional<Integer> overlongSubjectLengthOf(String message) {
        int length = message.lines().findFirst().map(subject -> subject.codePointCount(0, subject.length())).orElse(0);
        return length > BOUND ? Optional.of(length) : Optional.empty();
    }

    private static String reasonFor(int length) {
        return "is " + length + " characters long, over the " + BOUND + " allowed; " + ADVICE;
    }
}
