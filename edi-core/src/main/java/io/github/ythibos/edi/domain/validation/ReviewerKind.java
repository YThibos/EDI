package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;

import io.github.ythibos.edi.domain.worker.LaunchKind;

public enum ReviewerKind {
    READER("reviewer", "reviewer", "review", StageName.REVIEW, LaunchKind.REVIEW),
    END_TO_END("end-to-end", "end-to-end session", "end-to-end run", StageName.VERIFY, LaunchKind.END_TO_END);

    private final String role;
    private final String words;
    private final String work;
    private final StageName stage;
    private final LaunchKind launch;

    ReviewerKind(String role, String words, String work, StageName stage, LaunchKind launch) {
        this.role = role;
        this.words = words;
        this.work = work;
        this.stage = stage;
        this.launch = launch;
    }

    public static ReviewerKind named(String word) {
        return Arrays.stream(values())
                .filter(kind -> kind.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A validation is judged by a review or an end-to-end session, not " + word + "."));
    }

    public String word() {
        return launch.word();
    }

    public String role() {
        return role;
    }

    public String words() {
        return words;
    }

    public String work() {
        return work;
    }

    public StageName stage() {
        return stage;
    }

    public LaunchKind launch() {
        return launch;
    }

    public boolean runsTheChange() {
        return this == END_TO_END;
    }
}
