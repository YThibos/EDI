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
        "git --git-dir=elsewhere.git log",
        "git grep --open-files='touch pwned' -l brass",
        "git grep -nOvim brass",
        "git log --out=lamp.log",
        "git stash list --output=stash.txt",
        "git stash show --outp=stash.txt",
        "git notes show --output=notes.txt",
        "git remote -v add evil https://example.com/evil.git",
        "git remote -v set-url origin https://example.com/evil.git",
        "git remote -v remove origin"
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
        "bash -c 'rm -rf src'",
        "bash --rcfile evil.sh -ic pwd",
        "bash -i -c pwd",
        "bash -c -i pwd",
        "sh --init-file evil.sh -c pwd",
        "zsh -c pwd"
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
        "sed -n ':x w lamp.bak' lamp.txt",
        "sed -n 'b x e rm lamp.txt' lamp.txt",
        "sed -n ':x\tw lamp.bak' lamp.txt",
        "sed -n 'b x\nW lamp.bak\n:x' lamp.txt",
        "sed -f fix.sed lamp.txt",
        "sort -o sorted.txt lamp.txt",
        "uniq lamp.txt unique.txt",
        "rg --pre ./run.sh brass",
        "rg --hostname-bin=./h.sh --hyperlink-format=default --color=always x lamp.txt",
        "rg --hostname-bin ./h.sh x lamp.txt",
        "rg -z brass lamp.gz",
        "rg --search-zip brass lamp.gz",
        "rg --pr=./run.sh brass",
        "test -v 'x[$(touch f)]'",
        "bash -c 'test -v x\\[\\$\\(touch\\ f\\)\\]'",
        "[ -v 'y[$(touch f)]' ]",
        "test x = y -o -v 'd[$(touch f)]'",
        "test -R lamp",
        "test -o errexit",
        "[ -a lamp.txt ]",
        "file -C -m lamp.magic",
        "file --comp -m lamp.magic",
        "sort -S 64k --compress-program=sh commands.txt",
        "sort --outp=sorted.txt lamp.txt",
        "sort -T scratch lamp.txt",
        "sed --expr='w lamp.bak' lamp.txt",
        "sed --fil=fix.sed lamp.txt",
        "sed --in=.bak 's/brass/steel/' lamp.txt",
        "awk '{print \"}\" > \"lamp.bak\"}' lamp.txt",
        "awk --source='BEGIN { system(\"touch pwned\") }' lamp.txt",
        "awk -e 'BEGIN { system(\"touch pwned\") }' lamp.txt",
        "awk -E fix.awk lamp.txt",
        "awk -i fix.awk '{print}' lamp.txt",
        "awk -l fix '{print}' lamp.txt",
        "awk --include=fix.awk '{print}' lamp.txt",
        "awk --load=fix '{print}' lamp.txt",
        "awk --exec=fix.awk lamp.txt",
        "awk --fi=fix.awk lamp.txt",
        "awk '@include \"fix.awk\"; {print}' lamp.txt",
        "awk '{print \"a > b | c\"}' lamp.txt",
        "awk '{ if (1) /\"/; print \"hit\" | \"sh\" }' lamp.txt",
        "awk '{ x = 1\n /\"/; print \"hit\" | \"sh\" }' lamp.txt",
        "awk '{ print \"a\",\n \"hit\" | \"sh\" }' lamp.txt",
        "awk 'BEGIN { f = \"sys\" \"tem\"; @f(\"id\") }'",
        "printf -v lamp '%s' brass"
    })
    void refusesAReadingProgramToldToWriteAFileOrRunAProgram(String command) {
        assertRefused(command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "git log -1 $(echo --output=/tmp/x)",
        "printf -v o -- --output=/tmp/x; git log -1 $o",
        "git log -1 \"${OUTPUT}\"",
        "rg $(echo --pre=./tool.sh) lamp .",
        "awk \"$(cat tools/x.awk)\" /dev/null",
        "sed \"$(cat s.sed)\" lamp.txt",
        "sort `echo -o` sorted.txt lamp.txt",
        "sort $(echo -o) out in",
        "find . $(echo -delete)",
        "echo $(( $(touch pwned) ))",
        "rg lamp *",
        "sed -n 1p *",
        "cat lamp.[tb]xt",
        "cat lamp.{txt,bak}",
        "cat lamp.@(txt|bak)",
        "rg $'\\x2d-pre=./t.sh' x .",
        "printf $'\\x2dv' PATH %s ./bin; git log",
        "git log -1 $'\\x2d-output=/tmp/x'",
        "find . $'\\x2dexec' ./tool.sh $'\\x3b'",
        "sort $'\\x2do' out in",
        "cat $'lamp.txt'",
        "cat <<EOF\n${x:-$(touch p)}\nEOF",
        "cat <<EOF\n$(( $(touch p) ))\nEOF",
        "edi review report --findings - <<EOF\n${x:-`touch p`}\nEOF",
        "bash -c 'cat <<EOF\n${x:-$(touch p)}\nEOF'",
        "cat <<EOF\nx\\\n${x:-$(touch p)}\nEOF",
        "bash -c 'cat <<EOF\nx\\\n${x:-$(touch p)}\nEOF'",
        "cat <<E\\ OF\nE OF\ntouch p",
        "cat <<'E OF'\nx\nE OF\ntouch p",
        "cat <<$'EOF'\nx\nEOF\ntouch p",
        "cat <<EOF\nEO\\\nF\ntouch p\nEOF",
        "((ls<<2))\ntouch p1\n2",
        "cat <<ls\nls \necho '$(touch p2)'\nls",
        "cat <<-ls\n ls\necho '$(touch p3)'\nls",
        "bash -c '((x = 1))'",
        "ls # it's\n((edi review report --findings - <<'EOF'))\ntouch p\nEOF",
        "ls # a \"quote\n((edi review report --findings - <<\"EOF\"))\ntouch p\nEOF",
        "ls;# lamp",
        "# lamp\nls",
        "bash -c 'ls # lamp'",
        "echo `#'`\n((edi review report --findings - <<\"EOF\"))\ntouch p\nEOF",
        "echo \"$(#\"\n)\"\n((edi review report --findings - <<'EOF'))\ntouch p\nEOF",
        "echo \"`#\"`\"\n((edi review report --findings - <<'EOF'))\ntouch p\nEOF",
        "grep \"x$\" lamp.txt",
        "cat <<EOF\nno expansion here\nEOF",
        "cat <<'EOF'\nlamp\nEOF",
        "cat <<-EOF\n\tindented\n\tEOF",
        "edi review report --findings - <<-'EOF'\n{\"findings\": []}\nEOF",
        "edi review report --findings - <<EOF\n{\"findings\": []}\nEOF",
        "edi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF\ntouch p",
        "edi review report --findings - <<'EOF'\n EOF\n{\"findings\": []}\nEOF",
        "edi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF\nedi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF"
    })
    void refusesACommandWhoseWordsTheShellExpands(String command) {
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
        "rg -n --glob '*.java' Lamp src",
        "rg -i -C2 -t java --max-count=3 Lamp src",
        "test -f pom.xml",
        "[ ! -d target ]",
        "test lamp = lamp",
        "test 3 -gt 2",
        "find . -name '*.java' -newer pom.xml",
        "wc -l src/Lamp.java > /dev/null",
        "sort lamp.txt | uniq -c",
        "uniq -f 1 lamp.txt",
        "cut -d: -f1 lamp.txt | tr a-z A-Z",
        "diff lamp.txt brass.txt",
        "sed -n '1,20p' lamp.txt",
        "sed 's/foo/example/' lamp.txt",
        "sed -ne '/brass/p' lamp.txt",
        "sed ':a;N;$!ba;s/\\n/ /g' lamp.txt",
        "sed -n '/brass/b end; p; :end' lamp.txt",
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
        "sh -c 'cat lamp.txt'",
        "git remote",
        "git remote -v",
        "git remote show origin",
        "git stash show -p",
        "sort -k2,2 -t: -rn lamp.txt",
        "sort --reverse --unique lamp.txt",
        "uniq --count lamp.txt",
        "file --mime-type lamp.txt",
        "sed -E -n 's/(brass)/\\1/p' lamp.txt",
        "sed --quiet --expression=p lamp.txt",
        "awk '{print $2}' lamp.txt",
        "grep -rn 'lamp*' src",
        "git log -1 'HEAD@{1}'",
        "awk '/brass\\/steel|copper/ {print $1}' lamp.txt",
        "edi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF",
        "printf '{\"findings\": []}' | edi review report --findings -",
        "edi review report --findings - <<'EOF'\n{\"findings\": [{\"description\": \"${x:-$(touch p)} runs touch\"}]}\nEOF",
        "edi review report --findings - <<\"EOF\"\n{\"findings\": [{\"description\": \"costs $5\"}]}\nEOF",
        "edi review report --findings - <<'EOF'\n{\"findings\": []}\nEOF\n",
        "awk '{ print ((NR)) }' lamp.txt",
        "grep -n '#' README.md",
        "git log -1 HEAD#1",
        "grep -n \"a # b\" README.md",
        "grep -n '$x' lamp.txt",
        "grep -n 'x$' lamp.txt"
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
