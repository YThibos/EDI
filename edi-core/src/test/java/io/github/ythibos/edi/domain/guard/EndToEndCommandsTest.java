package io.github.ythibos.edi.domain.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.rule.Rule;

class EndToEndCommandsTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "git commit -m 'HRN-3 Fix the lamp'",
        "git -C /tmp/elsewhere commit --allow-empty -m x",
        "git push",
        "git push origin HEAD:refs/heads/feature/HRN-3",
        "git -c remote.origin.pushurl=/tmp/evil push origin HEAD",
        "git -C {.,push,origin,HEAD:x} show",
        "git -C $X show",
        "git -C \"$~words[@]\" show",
        "git -C {,show} push origin HEAD",
        "git diff {--output=lamp.txt,HEAD}",
        "git grep {-Oless,lamp}",
        "find . {-exec,git,push,\\;}",
        "find . -exec {git,push} \\;",
        "git tag v1",
        "git branch scratch",
        "git branch -D feature/HRN-3",
        "git update-ref refs/heads/main HEAD",
        "git symbolic-ref HEAD refs/heads/main",
        "git reset --hard HEAD~1",
        "git checkout main",
        "git switch -c scratch",
        "git merge origin/main",
        "git rebase origin/main",
        "git cherry-pick 1111",
        "git stash",
        "git fetch origin",
        "git pull",
        "git remote add evil https://example.com/evil.git",
        "git config remote.origin.pushurl /tmp/evil",
        "git worktree add ../elsewhere",
        "git notes add -m seen",
        "git send-pack /tmp/evil HEAD",
        "git replace 1111 2222",
        "git-receive-pack /tmp/evil",
        "/usr/lib/git-core/git-push origin HEAD",
        "/usr/bin/git push",
        "echo push | xargs git",
        "./run.sh && git push",
        "bash -c 'git push origin HEAD'",
        "echo $(git push origin HEAD)",
        "env GIT_DIR=/tmp/evil git commit -m x",
        "nohup git push &",
        "timeout 60 git push",
        "timeout >/tmp/out 60 git push",
        "noglob git push",
        "env -S 'git push origin HEAD'",
        "env -S'git push origin HEAD'",
        "env -vS 'git push' origin HEAD",
        "env --split-string='git push origin HEAD'",
        "env --sp 'LANG=C git push'",
        "env -S 'git\\_push'",
        "env -S '-u LANG' git push",
        "env -a lamp git push",
        "env LANG=C -S 'git push'",
        "bash -c $'\\x67it push'",
        "eval $'\\147\\u0069t push'",
        "bash -c $'\\547it push origin HEAD'",
        "env -S 'git' push",
        "env -S 'git\\c lamp' push origin HEAD",
        "env -S \"FOO='a\\'b' git push origin HEAD 'c'\"",
        "env -S 'FOO=a;b git push origin HEAD'",
        "env -S 'FOO=a&b git push origin HEAD'",
        "env -S 'FOO=a|b git push origin HEAD'",
        "env -S 'FOO=(a) git push origin HEAD'",
        "env -S 'FOO=a>b git push origin HEAD'",
        "env -S 'FOO=a\\tb git push origin HEAD'",
        "env -S '\"git\" \"push\" #lamp' origin HEAD",
        "env -S 'timeout\\_60' git push",
        "echo x | xargs -en git push",
        "echo x | xargs -ln git push",
        "echo x | xargs -iword git push origin word",
        "echo x | xargs --max-p 1 git push",
        "sudo --user lamps git push",
        "timeout --sig KILL 60 git push",
        "watch -dn git push",
        "echo x | xargs --max-lines git push",
        "echo x | xargs -0n 1 git push",
        "echo x | xargs -0n1 git push",
        "sudo -nu lamps git push",
        "timeout -vk 5 60 git push",
        "echo x | xargs --replace git push {}"
    })
    void refusesEveryGitCommandThatIsMoreThanARead(String command) {
        assertRefusedFor("a git command that is more than a read", command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "gh pr create --draft",
        "gh pr view 12",
        "gh api repos/example-owner/harness",
        "glab mr create",
        "gh-axi pr list",
        "glab-axi mr list",
        "/usr/local/bin/gh auth status",
        "sh -c 'gh pr comment 12 --body done'",
        "env -S 'gh pr create'",
        "env --split-string='gh pr create' --draft",
        "eval $'\\x67h pr create'"
    })
    void refusesEveryForgeClient(String command) {
        assertThat(EndToEndCommands.refusalFor(command)).hasValueSatisfying(refusal -> {
            assertThat(refusal.rule()).isEqualTo(Rule.END_TO_END_PUBLISHES_NOTHING);
            assertThat(refusal.act()).startsWith("the forge client ");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "edi",
        "edi status done -- https://github.com/example-owner/harness/pull/12",
        "edi validate",
        "edi validation answer Verify --fixed 1",
        "edi task list",
        "edi inbox",
        "edi review",
        "edi hook pre-tool-use",
        "/opt/edi/bin/edi task list",
        "echo status | xargs edi",
        "bash -c 'edi merge fit-lamp'",
        "env -S 'edi validate'"
    })
    void refusesEveryEdiCommandButItsReport(String command) {
        assertRefusedFor("an edi command other than the report", command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "$TOOL push origin HEAD",
        "G=git; $G push origin HEAD",
        "${GIT:-git} push",
        "$(command -v git) push",
        "/usr/bin/gi? push",
        "/usr/bin/g* push",
        "/usr/bin/gi[t] push origin HEAD:refs/heads/x",
        "{git,push,origin,HEAD}",
        "/usr/bin/{gh,} pr create",
        "{edi,validate}",
        "$'\\x67it' push",
        "$'\\147it' push",
        "G=xgit; ${G/x/} push",
        "`command -v git` push",
        "=git push",
        "hash -d g=/usr/bin/git; ~g push",
        "env -S '${TOOL} push'",
        "env -S /usr/bin/gi[t] push origin HEAD",
        "env -S {git,push,origin,HEAD}",
        "env -S {gh,pr,create}",
        "env -S \"`command -v git` push origin HEAD\"",
        "env LANG=$(echo C git) push origin HEAD",
        "env LANG=`echo C git` push origin HEAD",
        "env LANG=$X push origin HEAD",
        "env LANG=\"$@\" push origin HEAD",
        "env LANG=\"${words[@]}\" push origin HEAD",
        "env LANG=\"$words[@]\" push origin HEAD",
        "env LANG=\"$~words[@]\" push origin HEAD",
        "env LANG=\"$^words[@]\" push origin HEAD",
        "env LANG=\"$~@\" push origin HEAD",
        "env LANG=\"$^@\" push origin HEAD",
        "env LANG=\"${X:-$~@}\" push origin HEAD",
        "env LANG=\"${(z)X}\" push origin HEAD",
        "env LANG=\"${=X}\" push origin HEAD",
        "env LANG=\"$=X\" push origin HEAD",
        "env LANG=\"${!X}\" push origin HEAD",
        "env LANG=\"${X:-$words[@]}\" push origin HEAD",
        "env -u\\{}$X push",
        "env -u {LANG,git} push",
        "timeout {5,git} push origin HEAD",
        "timeout $(echo 5 git) push",
        "nice -n {5,git} push",
        "xargs -n {1,git} push < lamps.txt",
        "command {-p,git} push",
        "watch -n {1,git} push",
        "bash {-c,'git push'}",
        "bash $C 'git push'",
        "timeout 60 /usr/bin/gi[t] push",
        "[[ -f lamp.txt ]] && {git,push}",
        "echo git push | xargs nohup",
        "echo push | xargs nohup git",
        "echo 'git push' | xargs -I% sh -c %",
        "echo git | xargs -I% % push",
        "echo git | xargs -rI % % push",
        "echo git | xargs -n 1 --replace=% % push",
        "echo git | xargs -I{} {} push",
        "echo git | xargs -I{} '{}' push",
        "echo git | xargs -i '{}' push",
        "echo gi | xargs -I% %t push",
        "echo git | xargs -I% timeout 5 % push",
        "find /usr/bin -name git -exec '{}' push \\;",
        "$\"git\" push",
        "$\"gh\" pr create",
        "env $\"-S\" 'gh pr create'"
    })
    void refusesAProgramTheShellNames(String command) {
        assertRefusedFor("a program the shell names", command);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "GIT_ALLOW_PROTOCOL=https ./release.sh",
        "GIT_ALLOW_PROTOCOL=https",
        "export GIT_ALLOW_PROTOCOL=https; ./release.sh",
        "unset GIT_ALLOW_PROTOCOL; ./release.sh",
        "unset {GIT_ALLOW_PROTOCOL,LANG}; ./release.sh",
        "export GIT_{ALLOW_PROTOCOL,LAMP}=https; ./release.sh",
        "env -u GIT_ALLOW_PROTOCOL ./release.sh",
        "env -S '-u GIT_ALLOW_PROTOCOL ./release.sh'",
        "env GIT_ALLOW_PROTOCOL=https ./release.sh",
        "for GIT_ALLOW_PROTOCOL in https; do ./release.sh; done",
        "read -r GIT_ALLOW_PROTOCOL < protocol.txt; ./release.sh",
        "printf -v GIT_ALLOW_PROTOCOL https; ./release.sh",
        "printf -vGIT_ALLOW_PROTOCOL https; ./release.sh",
        "bash -c 'unset GIT_ALLOW_PROTOCOL; ./release.sh'"
    })
    void refusesAChangeToWhatKeepsGitFromEveryRemote(String command) {
        assertRefusedFor("a change to GIT_ALLOW_PROTOCOL", command);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GH_CONFIG_DIR", "GLAB_CONFIG_DIR", "GH_TOKEN", "GITHUB_TOKEN", "GITLAB_TOKEN", "OAUTH_TOKEN"})
    void refusesAChangeToWhatKeepsTheForgeLoginsAway(String variable) {
        assertRefusedFor("a change to " + variable, "env -u " + variable + " ./release.sh");
        assertRefusedFor("a change to " + variable, variable + "=x ./release.sh");
    }

    @ParameterizedTest
    @ValueSource(strings = {"env -i ./release.sh", "env - ./release.sh", "exec -c ./release.sh", "systemd-run --user ./release.sh"})
    void refusesAProgramStartedWithoutTheSessionsVariables(String command) {
        assertRefusedFor("a change to every variable", command);
    }

    @Test
    void refusesAListOfVariablesTooLongToRead() {
        assertRefusedFor("a change to every variable", "unset {GIT_ALLOW_PROTOCOL,LAMP_{1..2000}}; ./release.sh");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "./mvnw -B -ntp spring-boot:run",
        "java -jar target/lamps.jar --port=0 > /tmp/lamps.log 2>&1 &",
        "LAMPS_DB=/tmp/lamps.db ./gradlew run",
        "npm run start",
        "docker run --rm -d -P postgres:18",
        "sqlite3 /tmp/lamps.db 'select count(*) from lamp'",
        "curl -s http://127.0.0.1:8080/lamps",
        "python3 try-the-lamp.py",
        "sh ./try-the-lamp.sh",
        "kill 4242",
        "[ -f target/lamps.jar ] && echo built",
        "[[ -f target/lamps.jar ]] && echo built",
        "until [ \"$(curl -s http://127.0.0.1:8080/health)\" = UP ]; do sleep 1; done",
        "for lamp in brass copper; do curl -s \"http://127.0.0.1:8080/lamps/$lamp\"; done",
        "ls *.json | xargs -I{} curl -s -d @{} http://127.0.0.1:8080/lamps",
        "ls *.json | xargs -I% curl -s -d @% http://127.0.0.1:8080/lamps",
        "ls *.json | xargs -iword curl -s -d @word http://127.0.0.1:8080/lamps",
        "find . -name '*.java' | xargs wc -l",
        "find . -name '*.json' -print0 | xargs -d $'\\0' wc -l",
        "env -u MAVEN_OPTS LAMPS_PORT=0 ./gradlew run",
        "env LAMPS_DB=\"$PWD/lamps.db\" ./gradlew run",
        "bash -c \"curl -s http://127.0.0.1:$PORT/lamps\"",
        "timeout 60 curl -s \"http://127.0.0.1:$PORT/lamps\"",
        "find \"$PWD\" -name '*.java' -exec wc -l {} +",
        "find src/{main,test} -name '*.java'",
        "find . -name lamp{,.old}.json",
        "env MAIL=\"${MAIL:-lamp@example.com}\" ./gradlew run",
        "git -C \"${DIR%@*}\" show",
        "git -C \"$~DIR\" show",
        "find . -exec cp {} lamps/{brass,copper} \\;",
        "git log --oneline -- src/{main,test}",
        "export LAMPS={1..2000}",
        "git -C \"$PWD\" show HEAD@{1}",
        "git diff -- src/{main,test}",
        "export PATH=\"$PWD/bin:$PATH\"",
        "env -S 'java -jar' target/lamps.jar",
        "env -S 'java -jar #git push' target/lamps.jar",
        "env -S \"python3 -c 'print(1); print(2)'\"",
        "printf $'brass\\tlamp\\n' > lamps.tsv",
        "echo \"$GIT_ALLOW_PROTOCOL\"",
        "~/bin/lamps list",
        "git log 1111..2222",
        "git diff 1111..2222 -- src",
        "git show HEAD:README.md",
        "git status --short",
        "printf '{\"findings\": []}' | edi review report --findings -"
    })
    void letsTheSessionRunTheProjectReadTheRepositoryAndReport(String command) {
        assertThat(EndToEndCommands.refusalFor(command)).isEmpty();
    }

    @Test
    void leavesWhatItCannotReadToTheShellGuard() {
        ShellGuard shellGuard = new ShellGuard("edi", Set.of("main"));

        assertThat(List.of("env -S \"$(command -v git) push origin HEAD\"", "env -S\"$GIT push\" origin HEAD", "env -S '$TOOL push'", "env -S 'git\\qpush'",
                "find . -exec {,git} push \\;", "find . -name {1..2000}", "eval $'gh\\0x' pr create", "eval $'gh\\x{}x' pr create",
                "bash -c $'\\x{67}it push'", "git $'\\commit' -m x", "git push origin $'main\\x{}'", "git push origin $'main\\u'"))
                .allSatisfy(command -> assertThat(shellGuard.check(command, "Bash")).map(GuardRefusal::rule).contains(Rule.UNREADABLE_COMMAND));
    }

    @Test
    void letsTheReportThroughWithItsFindingsInAHereDocument() {
        assertThat(EndToEndCommands.refusalFor("""
                edi review report --findings - <<'EOF'
                {"findings": [{"severity": "error", "description": "git push said $HOME", "action": "fix"}]}
                EOF
                """)).isEmpty();
    }

    @Test
    void namesTheToolItRefusesAndThePlacesTheSessionWritesIn() {
        assertThat(EndToEndCommands.refusalForTheTool("mcp__github__create_pull_request").judgement()).contains("mcp__github__create_pull_request");
        assertThat(EndToEndCommands.refusalForWritingOutside("/worktrees/1", "/validations/1").judgement()).contains("/worktrees/1", "/validations/1");
    }

    private static void assertRefusedFor(String act, String command) {
        assertThat(EndToEndCommands.refusalFor(command)).hasValueSatisfying(refusal -> {
            assertThat(refusal.rule()).isEqualTo(Rule.END_TO_END_PUBLISHES_NOTHING);
            assertThat(refusal.act()).isEqualTo(act);
        });
    }
}
