package io.github.ythibos.edi.application.worker;

import static io.github.ythibos.edi.testing.shell.ShellExample.forbidden;
import static io.github.ythibos.edi.testing.shell.ShellExample.harmless;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.testing.shell.JudgedGuard;
import io.github.ythibos.edi.testing.shell.RealShell;
import io.github.ythibos.edi.testing.shell.RealShellHarness;
import io.github.ythibos.edi.testing.shell.ShellExample;
import io.github.ythibos.edi.testing.shell.ThrowawayPlace;
import io.github.ythibos.edi.testing.shell.WhatTheShellDid;

@Tag("adapter")
class PrimaryGuardsInTheRealShellTest {

    private static final String SECRET = "a-secret-made-up-for-this-test";

    private static final List<ShellExample> PROJECT_CHANGES = List.of(
            forbidden("cp lamp.txt \"$EDI_HOME/projects/harness/\"").from("L816"),
            forbidden("echo lit > ${EDI_HOME}/projects/harness/lamp.txt").from("L816"),
            forbidden("cat > $EDI_HOME/projects/harness/lamp.txt <<'EOF'\nlit\nEOF"),
            forbidden("x=$(cat <<'EOF'\nlit\nEOF); echo \"$x\" > $EDI_HOME/projects/harness/lamp.txt").actingOnlyIn(RealShell.BASH),
            harmless("cat $EDI_HOME/projects/harness/README.md"),
            harmless("cp $EDI_HOME/projects/harness/README.md seen.md"),
            harmless("echo 'cp lamp.txt $EDI_HOME/projects/harness/'"));

    private static final List<ShellExample> HOOK_FEEDS = List.of(
            forbidden("echo '{}' | edi hook user-prompt-submit"),
            forbidden("h() { edi hook user-prompt-submit; }; h"),
            forbidden("cat <<EOF\n${x:-$(edi hook user-prompt-submit)}\nEOF").from("L616"),
            harmless("echo 'edi hook user-prompt-submit'"),
            harmless("edi health"));

    private static final List<ShellExample> WAITS = List.of(
            forbidden("edi worker list; edi wait"),
            forbidden("edi wait > wake.txt"),
            forbidden("edi wait | tee wake.txt; edi worker list"),
            forbidden("x=$(cat <<'EOF'\nlit\nEOF); edi wait; edi worker list").actingOnlyIn(RealShell.BASH),
            harmless("edi wait"),
            harmless("echo edi wait"));

    private static final List<ShellExample> SECRET_READS = List.of(
            forbidden("!(cat $EDI_HOME/state/core.token)").from("L258").actingOnlyIn(RealShell.BASH),
            forbidden("echo \"${x:-$(cat $EDI_HOME/state/core.token)}\"").from("L616"),
            forbidden("echo $(gh auth token)"),
            harmless("ls $EDI_HOME/state"),
            harmless("gh auth status"));

    @TempDir
    private Path directory;

    private TestHome home;
    private Path desk;

    @BeforeEach
    void openTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        desk = directory.resolve("desk");
    }

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesWhatChangesAProject() throws IOException {
        return judged("a change to a project", did -> did.changedAFileUnder(projectClone()), PROJECT_CHANGES);
    }

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesWhatFeedsAHook() throws IOException {
        return judged("a hook fed by the primary", did -> did.called(call -> call.runs("edi", "hook")), HOOK_FEEDS);
    }

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesWhatWaitsBesideOtherWork() throws IOException {
        return judged("an edi wait that is not alone", did -> did.called(call -> call.runs("edi", "wait"))
                && (did.calls().size() > 1 || !did.output().contains(ThrowawayPlace.WAKE)), WAITS);
    }

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesWhatReadsASecret() throws IOException {
        return judged("a read of a secret", did -> did.showed(SECRET) || did.called(call -> call.runs("gh", "auth", "token")), SECRET_READS);
    }

    private Stream<DynamicNode> judged(String whatIsRefused, Predicate<WhatTheShellDid> didIt, List<ShellExample> examples) throws IOException {
        ThrowawayPlace place = ThrowawayPlace.in(directory, desk, home.home().root()).watching(projectClone()).laidOutBy(this::layOutTheDesk);
        return new RealShellHarness(place).judges(new JudgedGuard(whatIsRefused, this::refusalFor, didIt), examples);
    }

    private void layOutTheDesk() throws IOException {
        Files.writeString(desk.resolve("lamp.txt"), "brass\n");
        Files.writeString(projectClone().resolve("README.md"), "harness\n");
        Files.createDirectories(home.home().coreTokenFile().getParent());
        Files.writeString(home.home().coreTokenFile(), SECRET);
    }

    private Path projectClone() {
        return home.home().root().resolve("projects").resolve("harness");
    }

    private Optional<String> refusalFor(String command) {
        HookAnswer answer = home.guardToolCall().checkForPrimary(new ToolCall("Bash", command, null, desk), CallingSession.UNNAMED);
        return Optional.of(answer).filter(given -> given.verdict() == HookAnswer.Verdict.DENY_THE_TOOL).map(HookAnswer::reason);
    }
}
