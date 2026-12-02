package io.github.ythibos.edi.domain.guard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.rule.Rule;

class ReviewerWritesTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "echo dim > lamp.txt",
        "printf 'x' >> docs/notes.md",
        "tee lamp.txt < /dev/null",
        "sed -i 's/brass/steel/' lamp.txt",
        "cp lamp.txt lamp.bak",
        "rm lamp.txt",
        "mkdir scratch",
        "chmod +x run.sh",
        "patch -p1 < fix.diff",
        "./mvnw -q test -Pfast",
        "mvn verify",
        "npm ci",
        "make",
        "git commit -m 'Fix the lamp'",
        "git -C /tmp/copy add .",
        "git checkout -- lamp.txt",
        "git restore lamp.txt",
        "git reset --hard HEAD~1",
        "git push origin HEAD",
        "git fetch origin",
        "git stash",
        "git stash push -m keep",
        "git branch scratch",
        "git tag v1",
        "git config user.name Reviewer",
        "git worktree add ../elsewhere",
        "cd src && git apply ../fix.diff",
        "python3 -c \"open('lamp.txt', 'w')\"",
        "find . -name '*.orig' -delete",
        "bash -c 'rm -rf src'",
        "xargs rm < doomed.txt",
        "eval 'git commit -m x'",
        "git bisect start HEAD~3",
        "git bisect good",
        "git format-patch 1111..2222",
        "git clone https://example.com/lamp.git lamp",
        "git archive -o lamp.tar HEAD",
        "git diff --output=lamp.diff 1111..2222",
        "git grep -Ovim brass",
        "git -c core.fsmonitor=./run.sh status",
        "curl -o lamp.html https://example.com/lamp",
        "curl -sSLO https://example.com/lamp.txt",
        "curl --output=lamp.html https://example.com/lamp",
        "curl --remote-name https://example.com/lamp.txt",
        "awk '{print > \"lamp.txt\"}' brass.txt",
        "awk '{system(\"rm lamp.txt\")}' brass.txt",
        "gh pr review 12 --approve",
        "gh pr comment 12 --body 'Looks right'",
        "gh issue close 7",
        "gh api -X POST repos/harbour/lamp/pulls/12/reviews",
        "gh api repos/harbour/lamp/issues/7/comments -f body=hello",
        "glab mr approve 12",
        "glab mr note 12 -m 'Looks right'"
    })
    void refusesEveryCommandThatChangesAFileTheRepositoryOrBuildsTheProject(String command) {
        assertThat(ReviewerWrites.refusalFor(command)).as(command)
                .hasValueSatisfying(refusal -> assertThat(refusal.rule()).isEqualTo(Rule.REVIEWER_READS_ONLY));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "git diff 1111..2222",
        "git log --oneline 1111..2222",
        "git show 2222:lamp.txt",
        "git -C /tmp/copy diff --stat main...HEAD",
        "git status --short",
        "git blame lamp.txt",
        "git branch --show-current",
        "git branch -a",
        "git stash list",
        "git worktree list",
        "git config --get user.name",
        "cat lamp.txt",
        "grep -rn lamp src | head -20",
        "rg --line-number brass 2>/dev/null",
        "find . -name '*.java' -newer pom.xml",
        "wc -l src/Lamp.java > /dev/null",
        "edi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF",
        "printf '{\"findings\": []}' | edi review report --findings -",
        "git ls-files",
        "git rev-parse HEAD",
        "git merge-base main HEAD",
        "git cat-file -p HEAD",
        "git -C /tmp/copy grep -n brass",
        "curl -sSL https://example.com/lamp.txt",
        "awk '{print $1}' lamp.txt",
        "gh pr view 12",
        "gh pr diff 12",
        "gh pr checks 12",
        "gh run list --branch feature/HRN-3",
        "gh api repos/harbour/lamp/pulls/12",
        "gh api --method GET repos/harbour/lamp/pulls -f state=open",
        "glab mr view 12"
    })
    void letsAReviewerReadTheChangeAndReportIt(String command) {
        assertThat(ReviewerWrites.refusalFor(command)).as(command).isEmpty();
    }

    @Test
    void refusesEveryFileWriteOfAReviewer() {
        assertThat(ReviewerWrites.refusalForWriting()).hasValueSatisfying(refusal -> assertThat(refusal.rule()).isEqualTo(Rule.REVIEWER_READS_ONLY));
    }
}
