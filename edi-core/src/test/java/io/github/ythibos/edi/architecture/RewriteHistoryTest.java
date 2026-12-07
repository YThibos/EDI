package io.github.ythibos.edi.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.tngtech.archunit.core.importer.ClassFileImporter;

class RewriteHistoryTest {

    @ParameterizedTest
    @ValueSource(classes = {Rebasing.class, PullingWithARebase.class, Amending.class, ForcePushing.class, PushingWithALease.class,
        PushingAForcedRefspec.class})
    void recognisesAGitCallThatRewritesHistory(Class<?> rewriting) {
        assertThatThrownBy(() -> noClasses().should(new RewriteHistory()).check(new ClassFileImporter().importClasses(rewriting)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(rewriting.getName() + ".run runs a git command that");
    }

    @Test
    void acceptsAPlainPushAndAForcedWorktreeRemovalInAnotherMethod() {
        assertThatCode(() -> noClasses().should(new RewriteHistory()).check(new ClassFileImporter().importClasses(PushingPlainly.class)))
                .doesNotThrowAnyException();
    }

    static final class Rebasing {
        List<String> run() {
            return List.of("rebase", "origin/main");
        }
    }

    static final class PullingWithARebase {
        List<String> run() {
            return List.of("-c", "pull.rebase=true", "pull");
        }
    }

    static final class Amending {
        List<String> run() {
            return List.of("commit", "--amend", "--no-edit");
        }
    }

    static final class ForcePushing {
        List<String> run() {
            return List.of("push", "--force", "origin");
        }
    }

    static final class PushingWithALease {
        List<String> run() {
            return List.of("push", "--force-with-lease=main", "origin");
        }
    }

    static final class PushingAForcedRefspec {
        List<String> run(String branch) {
            return List.of("push", "origin", "+" + branch);
        }
    }

    static final class PushingPlainly {
        List<String> run(String branch) {
            return List.of("push", "origin", branch);
        }

        List<String> discard(String worktree) {
            return List.of("worktree", "remove", "--force", worktree);
        }
    }
}
