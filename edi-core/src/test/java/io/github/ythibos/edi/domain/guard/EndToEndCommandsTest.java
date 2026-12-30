package io.github.ythibos.edi.domain.guard;

import static org.assertj.core.api.Assertions.assertThat;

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
        "timeout 60 git push"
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
        "GH_TOKEN=x gh pr merge 12"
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
        "bash -c 'edi merge fit-lamp'"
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
        "/usr/bin/g* push"
    })
    void refusesAProgramTheShellNames(String command) {
        assertRefusedFor("a program the shell names", command);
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
