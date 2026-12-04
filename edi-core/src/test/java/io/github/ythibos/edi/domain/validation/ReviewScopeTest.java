package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class ReviewScopeTest {

    private static final String REVIEWED = "1111";
    private static final NewCommit FIX = new NewCommit("2222", List.of(REVIEWED), false);
    private static final NewCommit MERGE_OF_THE_TARGET = new NewCommit("3333", List.of(REVIEWED, "9999"), true);

    @Test
    void readsTheDeltaWhenNoNewCommitMergesTheTarget() {
        assertThat(ReviewScope.after(REVIEWED, List.of(FIX, new NewCommit("4444", List.of("2222"), false)))).isEqualTo(ReviewScope.deltaFrom(REVIEWED));
        assertThat(ReviewScope.after(REVIEWED, List.of())).isEqualTo(ReviewScope.deltaFrom(REVIEWED));
    }

    @Test
    void readsTheConflictFixWhenTheNewCommitsAreAMergeOfTheTargetAndTheCommitsAfterIt() {
        assertThat(ReviewScope.after(REVIEWED, List.of(MERGE_OF_THE_TARGET, new NewCommit("4444", List.of("3333"), false))))
                .isEqualTo(ReviewScope.conflictFix(REVIEWED, "3333"));
    }

    @Test
    void readsTheWholeChangeWhenAMergeOfTheTargetFollowsOtherNewCommits() {
        NewCommit mergeAfterTheFix = new NewCommit("3333", List.of("2222", "9999"), true);

        assertThat(ReviewScope.after(REVIEWED, List.of(FIX, mergeAfterTheFix))).isEqualTo(ReviewScope.WHOLE_CHANGE);
        assertThat(ReviewScope.after(REVIEWED, List.of(MERGE_OF_THE_TARGET, new NewCommit("5555", List.of("3333", "8888"), false))))
                .isEqualTo(ReviewScope.WHOLE_CHANGE);
    }
}
