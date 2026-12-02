package io.github.ythibos.edi.domain.guard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.rule.Rule;

class ReadingProgramsTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "echo dim > lamp.txt",
        "printf 'x' >> docs/notes.md",
        "cat lamp.txt > lamp.bak",
        "sed -i 's/brass/steel/' lamp.txt",
        "sed --in-place 's/brass/steel/' lamp.txt",
        "find . -name '*.orig' -delete",
        "find . -name '*.java' -exec cat {} +"
    })
    void refusesAReadingProgramThatWritesAFile(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "git commit -m 'Fix the lamp'",
        "git -C /tmp/copy add .",
        "git checkout -- lamp.txt",
        "git reset --hard HEAD~1",
        "git push origin HEAD",
        "git fetch origin",
        "git stash",
        "git branch scratch",
        "git tag v1",
        "git config user.name Reviewer",
        "git worktree add ../elsewhere",
        "cd src && git apply ../fix.diff",
        "git bisect start HEAD~3",
        "git format-patch 1111..2222",
        "git clone https://example.com/lamp.git lamp",
        "git archive -o lamp.tar HEAD",
        "git diff --output=lamp.diff 1111..2222",
        "git grep -Ovim brass",
        "git -c core.fsmonitor=./run.sh status",
        "git --git-dir=elsewhere.git log"
    })
    void refusesEveryGitSubcommandAndOptionThatIsNotARead(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "./run.sh",
        "tools/fix.sh --all",
        "src/../bin/cat lamp.txt",
        "/usr/bin/git status"
    })
    void refusesAProgramGivenByAPath(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "bash run.sh",
        "sh tools/fix.sh",
        "zsh run.sh",
        "bash -c 'rm -rf src'"
    })
    void refusesAShellGivenAScriptFileAndChecksTheCommandsOfAShellGivenACommandString(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "GIT_CONFIG_PARAMETERS=\"'core.fsmonitor'='./run.sh'\" git status",
        "GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=core.fsmonitor GIT_CONFIG_VALUE_0=./run.sh git status",
        "GIT_EXTERNAL_DIFF=./run.sh git diff",
        "PAGER=./run.sh git log",
        "export GIT_CONFIG_PARAMETERS=\"'core.fsmonitor'='./run.sh'\"; git status",
        "LD_PRELOAD=./evil.so cat lamp.txt",
        "PATH=.:$PATH cat lamp.txt"
    })
    void refusesAProgramRunUnderAVariableTheScriptSets(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "python3 -c \"open('lamp.txt', 'w')\"",
        "mvn verify",
        "make",
        "curl -o/tmp/lamp.html https://example.com/lamp",
        "curl -sSL https://example.com/lamp.txt",
        "wget https://example.com/lamp.txt",
        "gh pr review 12 --approve",
        "gh pr view 12",
        "glab mr approve 12",
        "tee lamp.txt < /dev/null",
        "cp lamp.txt lamp.bak",
        "rm lamp.txt",
        "xargs rm < doomed.txt",
        "eval 'git commit -m x'"
    })
    void refusesEveryProgramThatIsNotAReadingOne(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "awk '{print > \"lamp.txt\"}' brass.txt",
        "awk '{print $1 | \"sort > out.txt\"}' brass.txt",
        "awk '{system(\"rm lamp.txt\")}' brass.txt",
        "awk 'BEGIN { \"date\" | getline now }'",
        "awk -f fix.awk lamp.txt",
        "sed -n 'w lamp.bak' lamp.txt",
        "sed 's/brass/steel/w lamp.bak' lamp.txt",
        "sed '1e rm lamp.txt' lamp.txt",
        "sed -n -e p -e 'W lamp.bak' lamp.txt",
        "sed -f fix.sed lamp.txt",
        "sort -o sorted.txt lamp.txt",
        "uniq lamp.txt unique.txt",
        "rg --pre ./run.sh brass",
        "file -C -m lamp.magic"
    })
    void refusesAReadingProgramToldToWriteAFileOrRunAProgram(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "git diff 1111..2222",
        "git log --oneline 1111..2222",
        "git show 2222:lamp.txt",
        "git -C /tmp/copy diff --stat main...HEAD",
        "git --no-pager log -3",
        "git status --short",
        "git blame lamp.txt",
        "git branch --show-current",
        "git branch -a",
        "git stash list",
        "git worktree list",
        "git config --get user.name",
        "git ls-files",
        "git rev-parse HEAD",
        "git merge-base main HEAD",
        "git cat-file -p HEAD",
        "git -C /tmp/copy grep -n brass",
        "cat lamp.txt",
        "head -n 20 lamp.txt && tail -5 lamp.txt",
        "ls -la src",
        "grep -rn lamp src | head -20",
        "rg --line-number brass 2>/dev/null",
        "find . -name '*.java' -newer pom.xml",
        "wc -l src/Lamp.java > /dev/null",
        "sort lamp.txt | uniq -c",
        "uniq -f 1 lamp.txt",
        "cut -d: -f1 lamp.txt | tr a-z A-Z",
        "diff lamp.txt brass.txt",
        "sed -n '1,20p' lamp.txt",
        "sed 's/foo/example/' lamp.txt",
        "sed -ne '/brass/p' lamp.txt",
        "awk 'NR > 1' lamp.txt",
        "awk '$3 > 100 {print $1}' report.txt",
        "awk -F'|' '{print $2}' docs/rules.md",
        "awk '/brass|steel/' lamp.txt",
        "jq '.findings | length' report.json",
        "stat lamp.txt && file lamp.txt",
        "cd src && pwd",
        "test -f lamp.txt && echo present",
        "[ -d src ] && printf '%s\\n' src",
        "bash -c 'git diff --stat'",
        "edi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF",
        "printf '{\"findings\": []}' | edi review report --findings -"
    })
    void letsAReviewerReadTheChangeAndReportIt(String command) {
        assertThat(ReadingPrograms.refusalFor(command)).as(command).isEmpty();
    }

    @Test
    void refusesEveryFileWriteOfAReviewer() {
        assertThat(ReadingPrograms.refusalForWriting()).hasValueSatisfying(refusal -> assertThat(refusal.rule()).isEqualTo(Rule.REVIEWER_READS_ONLY));
    }

    private static void assertRefused(String command) {
        assertThat(ReadingPrograms.refusalFor(command)).as(command)
                .hasValueSatisfying(refusal -> assertThat(refusal.rule()).isEqualTo(Rule.REVIEWER_READS_ONLY));
    }
}
