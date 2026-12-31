package io.github.ythibos.edi.domain.publish;

import java.util.List;

public final class SubjectLength {

    public static final int BOUND = 200;
    public static final String ADVICE = "put the report in the commit body after a blank line";

    private SubjectLength() {
    }

    public static List<PublishFinding> findIn(List<OutgoingSubject> subjects) {
        return subjects.stream().filter(SubjectLength::isOverTheBound).map(SubjectLength::findingOn).toList();
    }

    private static boolean isOverTheBound(OutgoingSubject subject) {
        return subject.length() > BOUND;
    }

    private static PublishFinding findingOn(OutgoingSubject subject) {
        return PublishFinding.onCommit(PublishRule.SUBJECT_LENGTH, "subject", subject.commitId(), reasonFor(subject.length()));
    }

    private static String reasonFor(int length) {
        return "is " + length + " characters long, over the " + BOUND + " allowed; " + ADVICE;
    }
}
