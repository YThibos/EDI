package io.github.ythibos.edi.adapter.git;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.forge.ForgeCalls;
import io.github.ythibos.edi.adapter.forge.GitHubForge;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.StandInScripts;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class BoundAccountPushTest {

    private static final String BOUND_ACCOUNT = "example-owner";
    private static final String BOUND_TOKEN = "token-of-the-bound-account";
    private static final String ACTIVE_TOKEN = "token-of-the-active-account";
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String TWO_ACCOUNTS = """
            #!/bin/sh
            if [ "$1 $2" = "auth token" ]; then
                user=
                while [ $# -gt 0 ]; do
                    case "$1" in
                        --user) user=$2; shift 2 ;;
                        *) shift ;;
                    esac
                done
                if [ "$user" = '%s' ]; then echo '%s'; else echo '%s'; fi
            elif [ "$1 $2" = "auth git-credential" ]; then
                cat > /dev/null
                printf 'username=x-access-token\\npassword=%%s\\n' "${GH_TOKEN:-%s}"
            fi
            """.formatted(BOUND_ACCOUNT, BOUND_TOKEN, ACTIVE_TOKEN, ACTIVE_TOKEN);

    @TempDir
    private Path directory;

    private final Git git = new Git(new ExternalPrograms());
    private Path served;
    private FixtureRepository clone;

    @BeforeEach
    void startTheProjectsRepositoryAndItsClone() throws IOException {
        assumeTrue(StandInGitServer.canServe(), "git http-backend is not installed, so no forge can be stood in for a push");
        served = Files.createDirectories(directory.resolve("forge/example-owner")).resolve("harness.git");
        FixtureRepository.at(directory).run("init", "--quiet", "--bare", served.toString());
        clone = FixtureRepository.initialise(Files.createDirectories(directory.resolve("clone"))).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
    }

    @Test
    void pushesTheHeadToItsBranchWithTheBoundAccountsTokenWhileAnotherAccountIsActive() throws IOException {
        try (StandInGitServer forge = StandInGitServer.servingOnlyTo(BOUND_TOKEN, served, "example-owner/harness")) {
            boundToItsAccount(forge);

            git.publishHead(clone.root(), clone.head(), BRANCH);

            assertThat(forge.presentedTokens()).isNotEmpty().containsOnly(BOUND_TOKEN);
            assertThat(FixtureRepository.at(served).run("rev-parse", "refs/heads/" + BRANCH).strip()).isEqualTo(clone.head());
        }
    }

    @Test
    void refusesAPushTheBranchCannotTakeWithoutForce() throws IOException {
        try (StandInGitServer forge = StandInGitServer.servingOnlyTo(BOUND_TOKEN, served, "example-owner/harness")) {
            boundToItsAccount(forge);
            String fitted = clone.head();
            git.publishHead(clone.root(), fitted, BRANCH);
            clone.run("switch", "--quiet", "--orphan", "rewritten");
            String elsewhere = clone.write("lamp.txt", "copper\n").commit("HRN-3 Fit a copper lamp instead").head();

            assertThatThrownBy(() -> git.publishHead(clone.root(), elsewhere, BRANCH)).isInstanceOf(ProgramFailure.class);
            assertThat(FixtureRepository.at(served).run("rev-parse", "refs/heads/" + BRANCH).strip()).isEqualTo(fitted);
        }
    }

    private void boundToItsAccount(StandInGitServer forge) throws IOException {
        clone.run("remote", "add", "origin", forge.url());
        Path gh = StandInScripts.installed(directory.resolve("bin/gh"), TWO_ACCOUNTS);
        GitHubForge gitHub = new GitHubForge(new ForgeCalls(new ExternalPrograms(), gh.toString(), ""), new JsonMapper());
        RegisteredForge registered = new RegisteredForge(ForgeRepository.registered(ForgeKind.GITHUB, forge.host(), "example-owner/harness"),
                BOUND_ACCOUNT);
        git.bindCredentials(clone.root(), forge.origin(), gitHub.credentialHelperFor(registered).orElseThrow());
    }
}
