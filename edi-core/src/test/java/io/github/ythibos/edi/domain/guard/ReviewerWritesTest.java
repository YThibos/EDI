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
        "eval 'git commit -m x'"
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
        "printf '{\"findings\": []}' | edi review report --findings -"
    })
    void letsAReviewerReadTheChangeAndReportIt(String command) {
        assertThat(ReviewerWrites.refusalFor(command)).as(command).isEmpty();
    }

    @Test
    void refusesEveryFileWriteOfAReviewer() {
        assertThat(ReviewerWrites.refusalForWriting()).hasValueSatisfying(refusal -> assertThat(refusal.rule()).isEqualTo(Rule.REVIEWER_READS_ONLY));
    }
}
