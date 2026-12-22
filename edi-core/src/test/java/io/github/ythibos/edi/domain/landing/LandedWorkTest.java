package io.github.ythibos.edi.domain.landing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class LandedWorkTest {

    private static final BranchCommit UNLANDED = new BranchCommit("1111111111111111", "HRN-3 Fit the lamp", false);
    private static final BranchCommit REBUILT = new BranchCommit("2222222222222222", "HRN-3 Fit the horn", true);
    private static final BranchCommit MERGE = new BranchCommit("5555555555555555", "HRN-3 Merge origin/main into the branch", false);

    @Test
    void isLandedWhenNothingIsUncommittedAndEveryCommitIsInTheBase() {
        assertThat(work(List.of(), List.of(), List.of(REBUILT), false, CaptainsCopy.NOT_DELIVERED_THERE).isLanded()).isTrue();
        assertThat(work(List.of(), List.of(), List.of(UNLANDED, REBUILT), true, CaptainsCopy.HOLDS_THE_HEAD).isLanded()).isTrue();
    }

    @Test
    void namesEveryPieceOfUnlandedWork() {
        LandedWork unlanded = work(List.of("lamp.txt"), List.of("vendor/tool/"), List.of(UNLANDED, REBUILT), false, CaptainsCopy.LACKS_THE_HEAD);

        assertThat(unlanded.isLanded()).isFalse();
        assertThat(unlanded.unlandedCommits()).containsExactly(UNLANDED);
        assertThat(unlanded.findings()).containsExactly(
                "lamp.txt is not committed",
                "vendor/tool/ is a repository nested in the copy, and nothing of it is landed",
                "commit 111111111111 the worker's words: \"HRN-3 Fit the lamp\" is not in origin/main",
                "the captain's checkout does not hold the branch's head");
    }

    @Test
    void landsEveryCommitUpToTheMergedHeadAndNamesOneAfterIt() {
        BranchCommit glazed = new BranchCommit("3333333333333333", "HRN-3 Glaze the lamp", false);
        BranchCommit late = new BranchCommit("4444444444444444", "HRN-3 Fit the cap", false);

        LandedWork merged = new LandedWork("origin/main", List.of(), List.of(), List.of(UNLANDED, glazed, late), List.of(), Set.of(UNLANDED.id(), glazed.id()),
                false, CaptainsCopy.NOT_DELIVERED_THERE);

        assertThat(merged.isLanded()).isFalse();
        assertThat(merged.unlandedCommits()).containsExactly(late);
        assertThat(merged.findings()).containsExactly("commit 444444444444 the worker's words: \"HRN-3 Fit the cap\" is not in origin/main");
    }

    @Test
    void namesAMergeBeyondTheBaseWhenNoOtherCommitCarriesTheContentTheBaseLacks() {
        LandedWork evil = new LandedWork("origin/main", List.of(), List.of(), List.of(REBUILT), List.of(MERGE), Set.of(), false,
                CaptainsCopy.NOT_DELIVERED_THERE);

        assertThat(evil.isLanded()).isFalse();
        assertThat(evil.unlandedCommits()).containsExactly(MERGE);
    }

    @Test
    void namesAMergeBesideAnotherCommitWhoseChangeTheBaseLacks() {
        LandedWork both = new LandedWork("origin/main", List.of(), List.of(), List.of(UNLANDED), List.of(MERGE), Set.of(), false,
                CaptainsCopy.NOT_DELIVERED_THERE);

        assertThat(both.unlandedCommits()).containsExactly(UNLANDED, MERGE);
    }

    @Test
    void landsAMergeUpToTheMergedHeadWhileTheBaseLacksTheContent() {
        LandedWork merged = new LandedWork("origin/main", List.of(), List.of(), List.of(UNLANDED), List.of(MERGE), Set.of(MERGE.id()), false,
                CaptainsCopy.NOT_DELIVERED_THERE);

        assertThat(merged.unlandedCommits()).containsExactly(UNLANDED);
    }

    @Test
    void landsAMergeBeyondTheBaseWhenTheBaseHoldsTheContent() {
        LandedWork leftover = new LandedWork("origin/main", List.of(), List.of(), List.of(), List.of(MERGE), Set.of(), true,
                CaptainsCopy.NOT_DELIVERED_THERE);

        assertThat(leftover.isLanded()).isTrue();
        assertThat(leftover.commitsAfterTheMergedHead()).containsExactly(MERGE);
    }

    private static LandedWork work(List<String> uncommitted, List<String> nested, List<BranchCommit> commits, boolean content, CaptainsCopy copy) {
        return new LandedWork("origin/main", uncommitted, nested, commits, List.of(), Set.of(), content, copy);
    }
}
