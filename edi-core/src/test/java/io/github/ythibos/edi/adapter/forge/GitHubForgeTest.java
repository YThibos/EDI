package io.github.ythibos.edi.adapter.forge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.LabelChange;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.testing.ForgeStandIns;
import tools.jackson.databind.json.JsonMapper;

class GitHubForgeTest {

    private static final RegisteredForge FORGE = new RegisteredForge(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"),
            "example-owner");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String OPEN_DRAFT = """
            {"number":7,"url":"https://github.com/example-owner/harness/pull/7","state":"OPEN","isDraft":true,"headRefName":"feature/HRN-3",
             "baseRefName":"main","headRefOid":"1111111111111111111111111111111111111111","mergeCommit":null,
             "mergedAt":null}""";
    private static final String MERGED_AT = "\"mergedAt\":\"2026-10-21T12:37:04Z\"";

    @TempDir
    private Path directory;

    private ForgeStandIns standIns;
    private GitHubForge forge;

    @BeforeEach
    void installTheStandIns() throws IOException {
        standIns = ForgeStandIns.in(directory.resolve("tools"));
        forge = new GitHubForge(new ForgeCalls(new ExternalPrograms(), standIns.gh(), standIns.glab()), new JsonMapper());
    }

    @Test
    void findsTheOpenPullRequestOfABranchUnderTheBoundAccount() throws IOException {
        standIns.answering("pr-list", "[" + OPEN_DRAFT + "]");

        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).containsExactly(new MergeRequestView(new MergeRequestAddress(FORGE.repository(), 7), MergeRequestState.OPEN, true,
                "feature/HRN-3", "main", "1111111111111111111111111111111111111111", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null, List.of()));
        assertThat(standIns.calls()).containsExactly(
                "auth token --hostname github.com --user example-owner",
                "pr list --repo github.com/example-owner/harness --head feature/HRN-3 --state all --json "
                        + "number,url,state,isDraft,headRefName,baseRefName,headRefOid,statusCheckRollup,mergeable,mergeCommit,mergedAt,labels");
        assertThat(standIns.tokens()).containsExactly("none", ForgeStandIns.TOKEN);
    }

    @Test
    void listsTheOpenIssuesOfTheRepositoryWithTheirLabels() throws IOException {
        standIns.answering("issue-list", "[{\"title\":\"HRN-3 Fit the lamp\",\"labels\":[{\"name\":\"backlog\"},{\"name\":\"priority-1-urgent\"}]}]");

        assertThat(forge.openIssues(FORGE)).containsExactly(new OpenIssue("HRN-3 Fit the lamp", List.of("backlog", "priority-1-urgent")));
        assertThat(standIns.calls()).last().isEqualTo("issue list --repo github.com/example-owner/harness --state open --limit 1000 --json title,labels");
    }

    @Test
    void readsTheBodyOfTheFirstIssueWhoseTitleOpensWithTheKeyOpenOrClosed() throws IOException {
        standIns.answering("issue-list", """
                [{"number":41,"title":"HRN-3 Fit the lamp again","body":"Later."},
                 {"number":12,"title":"HRN-3 Fit the lamp","body":"1. It lights."},
                 {"number":9,"title":"After HRN-3 the porch","body":"Another item."},
                 {"number":8,"title":"HRN-30 Hang the bell","body":"Another key."}]""");

        assertThat(forge.bodyOfTheIssueKeyed(FORGE, WorkKey.parse("HRN-3"))).contains("1. It lights.");
        assertThat(standIns.calls()).last().isEqualTo("issue list --repo github.com/example-owner/harness --state all --search \"HRN-3\" in:title"
                + " --limit 100 --json number,title,body");
    }

    @Test
    void findsNoIssueWhereNoneIsKeyedOrTheRepositoryKeepsNoneAndFailsOnAnyOtherError() throws IOException {
        standIns.answering("issue-list", "[]");
        assertThat(forge.bodyOfTheIssueKeyed(FORGE, WorkKey.parse("HRN-3"))).isEmpty();

        standIns.failing("issue-list", "the 'example-owner/harness' repository has disabled issues");
        assertThat(forge.bodyOfTheIssueKeyed(FORGE, WorkKey.parse("HRN-3"))).isEmpty();

        standIns.failing("issue-list", "error connecting to api.github.com");
        assertThatThrownBy(() -> forge.bodyOfTheIssueKeyed(FORGE, WorkKey.parse("HRN-3"))).isInstanceOf(ProgramFailure.class)
                .hasMessageContaining("error connecting to api.github.com");
    }

    @Test
    void listsNoPullRequestFromABranchWithoutOneAndAClosedOneAsClosed() throws IOException {
        standIns.answering("pr-list", "[]");
        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).isEmpty();

        standIns.answering("pr-list", "[" + OPEN_DRAFT.replace("\"OPEN\"", "\"CLOSED\"") + "]");
        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).extracting(MergeRequestView::state).containsExactly(MergeRequestState.CLOSED);
    }

    @Test
    void listsEveryPullRequestOfABranchWithAMergeReadAsLandedAndTimed() throws IOException {
        String merged = OPEN_DRAFT.replace("\"OPEN\"", "\"MERGED\"").replace("\"isDraft\":true", "\"isDraft\":false")
                .replace("\"mergeCommit\":null", "\"mergeCommit\":{\"oid\":\"3333\"}").replace("\"mergedAt\":null", MERGED_AT);
        String laterOpen = OPEN_DRAFT.replace("\"number\":7", "\"number\":8").replace("pull/7", "pull/8");

        standIns.answering("pr-list", "[" + merged + "," + laterOpen + "]");
        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).extracting(request -> request.address().number()).containsExactly(7, 8);

        standIns.answering("pr-list", "[" + merged + "]");
        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).singleElement().satisfies(request -> {
            assertThat(request.isMerged()).isTrue();
            assertThat(request.draft()).isFalse();
            assertThat(request.landedCommit()).isEqualTo("3333");
            assertThat(request.mergedAt()).isEqualTo(Instant.parse("2026-10-21T12:37:04Z"));
        });
    }

    @Test
    void readsTheChecksOnTheHeadAsPassedOnlyWhenEveryOnePassedAndAsFailedOnceOneFailed() throws IOException {
        String success = checkRun("1001", "build", "COMPLETED", "SUCCESS", "2026-11-17T10:00:00Z");
        String skipped = checkRun("1001", "deploy", "COMPLETED", "SKIPPED", "2026-11-17T10:00:00Z");
        String failure = checkRun("1001", "test", "COMPLETED", "FAILURE", "2026-11-17T10:00:00Z");
        String cancelled = checkRun("1001", "lint", "COMPLETED", "CANCELLED", "2026-11-17T10:00:00Z");
        String inProgress = checkRun("1001", "native", "IN_PROGRESS", "", "2026-11-17T10:00:00Z");
        String failedStatus = statusContext("sonar", "ERROR", "2026-11-17T10:00:00Z");
        String passedStatus = statusContext("sonar", "SUCCESS", "2026-11-17T10:00:00Z");

        assertThat(checksWith("[" + success + "," + skipped + "," + passedStatus + "]")).isEqualTo(HeadChecks.PASSED);
        assertThat(checksWith("[" + skipped + "]")).as("every check skipped").isEqualTo(HeadChecks.SKIPPED);
        assertThat(checksWith("[" + success + "," + failure + "," + inProgress + "]")).as("a failed check").isEqualTo(HeadChecks.FAILED);
        assertThat(checksWith("[" + success + "," + failedStatus + "]")).as("a failed status").isEqualTo(HeadChecks.FAILED);
        assertThat(checksWith("[" + success + "," + inProgress + "]")).as("a check still running").isEqualTo(HeadChecks.UNDECIDED);
        assertThat(checksWith("[" + success + "," + cancelled + "]")).as("a cancelled check").isEqualTo(HeadChecks.UNDECIDED);
        assertThat(checksWith("[]")).as("a head without checks").isEqualTo(HeadChecks.UNDECIDED);
        assertThat(checksWith("null")).as("no checks field").isEqualTo(HeadChecks.UNDECIDED);
    }

    @Test
    void readsOnlyTheLatestRunOfEachCheckOnTheHead() throws IOException {
        String failedFirst = checkRun("1001", "test", "COMPLETED", "FAILURE", "2026-11-17T10:00:00Z");
        String passedOnItsRerun = checkRun("1001", "test", "COMPLETED", "SUCCESS", "2026-11-17T10:30:00Z");
        String erroredFirst = statusContext("sonar", "ERROR", "2026-11-17T10:00:00Z");
        String passedOnItsRetry = statusContext("sonar", "SUCCESS", "2026-11-17T10:30:00Z");
        String passedFirst = checkRun("1001", "build", "COMPLETED", "SUCCESS", "2026-11-17T10:00:00Z");
        String failedOnItsRerun = checkRun("1001", "build", "COMPLETED", "FAILURE", "2026-11-17T10:30:00Z");

        assertThat(checksWith("[" + passedOnItsRerun + "," + failedFirst + "]")).as("a failed check passed on its re-run").isEqualTo(HeadChecks.PASSED);
        assertThat(checksWith("[" + erroredFirst + "," + passedOnItsRetry + "]")).as("an errored status passed on its retry").isEqualTo(HeadChecks.PASSED);
        assertThat(checksWith("[" + passedFirst + "," + failedOnItsRerun + "]")).as("a passed check failed on its re-run").isEqualTo(HeadChecks.FAILED);
    }

    @Test
    void keepsTheRunsOfOneCheckThatDifferentEventsStartedApart() throws IOException {
        String failedOnThePullRequest = checkRun("1001", "build", "COMPLETED", "FAILURE", "2026-11-17T10:00:00Z");
        String passedOnThePush = checkRun("1002", "build", "COMPLETED", "SUCCESS", "2026-11-17T10:00:01Z");

        assertThat(checksWith("[" + failedOnThePullRequest + "," + passedOnThePush + "]")).isEqualTo(HeadChecks.FAILED);
    }

    @Test
    void readsWhetherThePullRequestConflictsWithItsBase() throws IOException {
        assertThat(mergeabilityWith("\"MERGEABLE\"")).isEqualTo(Mergeability.MERGEABLE);
        assertThat(mergeabilityWith("\"CONFLICTING\"")).isEqualTo(Mergeability.CONFLICTING);
        assertThat(mergeabilityWith("\"UNKNOWN\"")).as("not computed yet").isEqualTo(Mergeability.UNDECIDED);
        assertThat(mergeabilityWith("null")).as("no mergeable field").isEqualTo(Mergeability.UNDECIDED);
    }

    @Test
    void marksAPullRequestReadyForReviewUnderTheBoundAccount() throws IOException {
        forge.markReady(FORGE, new MergeRequestAddress(FORGE.repository(), 7));

        assertThat(standIns.calls()).containsExactly("auth token --hostname github.com --user example-owner",
                "pr ready 7 --repo github.com/example-owner/harness");
        assertThat(standIns.tokens()).endsWith(ForgeStandIns.TOKEN);
    }

    @Test
    void readsTheTitleAndDescriptionOfAPullRequestUnderTheBoundAccount() throws IOException {
        standIns.answering("pr-view", "{\"title\":\"HRN-3 Fit the lamp\",\"body\":\"Fits the lamp.\\nIn the hall.\"}");

        RequestText text = forge.textOf(FORGE, new MergeRequestAddress(FORGE.repository(), 7));

        assertThat(text).isEqualTo(new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\nIn the hall."));
        assertThat(standIns.calls()).endsWith("pr view 7 --repo github.com/example-owner/harness --json title,body");
    }

    @Test
    void readsTheCommitAMergeLanded() throws IOException {
        standIns.answering("pr-view", OPEN_DRAFT.replace("\"OPEN\"", "\"MERGED\"").replace("\"mergeCommit\":null", "\"mergeCommit\":{\"oid\":\"3333\"}")
                .replace("\"mergedAt\":null", MERGED_AT));

        MergeRequestView merged = forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 7));

        assertThat(merged.isMerged()).isTrue();
        assertThat(merged.landedCommit()).isEqualTo("3333");
    }

    @Test
    void failsOnAMergedPullRequestWithoutAReadableMergeTime() throws IOException {
        String merged = OPEN_DRAFT.replace("\"OPEN\"", "\"MERGED\"").replace("\"mergeCommit\":null", "\"mergeCommit\":{\"oid\":\"3333\"}");
        MergeRequestAddress address = new MergeRequestAddress(FORGE.repository(), 7);

        standIns.answering("pr-view", merged);
        assertThatThrownBy(() -> forge.view(FORGE, address)).isInstanceOf(ProgramFailure.class)
                .hasMessage("gh shows " + address + " merged without a readable mergedAt: ''.");

        standIns.answering("pr-list", "[" + merged.replace("\"mergedAt\":null", "\"mergedAt\":\"yesterday\"") + "]");
        assertThatThrownBy(() -> forge.mergeRequestsFrom(FORGE, BRANCH)).isInstanceOf(ProgramFailure.class)
                .hasMessage("gh shows " + address + " merged without a readable mergedAt: 'yesterday'.");
    }

    @Test
    void refusesAnAnswerForAnotherRepository() throws IOException {
        standIns.answering("pr-view", OPEN_DRAFT.replace("example-owner/harness", "someone-else/harness"));

        assertThatThrownBy(() -> forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 7)))
                .isInstanceOf(ProgramFailure.class).hasMessageContaining("which is not https://github.com/example-owner/harness/pull/7");
    }

    @Test
    void opensADraftWithItsBodyOnStandardInput() throws IOException {
        standIns.answering("pr-create", "https://github.com/example-owner/harness/pull/7\n").answering("pr-list", "[" + OPEN_DRAFT + "]");

        MergeRequestView opened = forge.openDraft(FORGE, DraftProposal.forWork(BRANCH, new BaseBranch("main"), "Fit the lamp", "The brass lamp."));

        assertThat(opened.draft()).isTrue();
        assertThat(standIns.calls()).contains("pr create --repo github.com/example-owner/harness --draft --base main --head feature/HRN-3"
                + " --title HRN-3 Fit the lamp --body-file -");
        assertThat(standIns.body()).isEqualTo("The brass lamp.");
    }

    @Test
    void opensADraftWithItsReleaseLabelAndChangesTheLabelsWithTheText() throws IOException {
        standIns.answering("pr-create", "https://github.com/example-owner/harness/pull/7\n")
                .answering("pr-list", "[" + OPEN_DRAFT.replaceFirst("\\{", "{\"labels\":[{\"name\":\"release-patch\"}],") + "]");
        DraftProposal proposal = DraftProposal.forWork(BRANCH, new BaseBranch("main"), "Fit the lamp", "The brass lamp.");

        MergeRequestView opened = forge.openDraft(FORGE, proposal.carrying(Optional.of("release-patch")));
        forge.update(FORGE, opened, proposal.text(), new LabelChange(List.of("release-minor"), List.of("release-patch")));

        assertThat(opened.labels()).containsExactly("release-patch");
        assertThat(standIns.calls()).contains("pr create --repo github.com/example-owner/harness --draft --base main --head feature/HRN-3"
                        + " --title HRN-3 Fit the lamp --body-file - --label release-patch")
                .last().isEqualTo("pr edit 7 --repo github.com/example-owner/harness --title HRN-3 Fit the lamp --body-file -"
                        + " --add-label release-minor --remove-label release-patch");
    }

    @Test
    void updatesTheTitleAndDescriptionOfAPullRequestUnderTheBoundAccountWithItsBodyOnStandardInput() throws IOException {
        MergeRequestView open = new MergeRequestView(new MergeRequestAddress(FORGE.repository(), 7), MergeRequestState.OPEN, true, "feature/HRN-3", "main",
                "1111111111111111111111111111111111111111", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null, List.of());

        forge.update(FORGE, open, new RequestText("HRN-3 Fit the lamp", "The brass lamp.\nAt the bow."), LabelChange.NONE);

        assertThat(standIns.calls()).containsExactly("auth token --hostname github.com --user example-owner",
                "pr edit 7 --repo github.com/example-owner/harness --title HRN-3 Fit the lamp --body-file -");
        assertThat(standIns.tokens()).endsWith(ForgeStandIns.TOKEN);
        assertThat(standIns.body()).isEqualTo("The brass lamp.\nAt the bow.");
    }

    @Test
    void requiresTheBoundAccountByReadingItsTokenWhateverAccountIsActive() throws IOException {
        forge.requireTheBoundAccount(FORGE);

        assertThat(standIns.calls()).containsExactly("auth token --hostname github.com --user example-owner");
    }

    @Test
    void knowsWhetherTheBoundAccountMayChangeWorkflows() throws IOException {
        standIns.answering("auth-status", """
                {"hosts":{"github.com":[{"login":"someone-else","scopes":"repo, workflow"},{"login":"example-owner","scopes":"gist, repo"}]}}""");
        assertThat(forge.mayChangeWorkflows(FORGE)).isFalse();

        standIns.answering("auth-status", """
                {"hosts":{"github.com":[{"login":"example-owner","scopes":"gist, read:org, repo, workflow"}]}}""");
        assertThat(forge.mayChangeWorkflows(FORGE)).isTrue();
    }

    @Test
    void bindsGitTransportToTheAccountThroughGh() {
        assertThat(forge.credentialHelperFor(FORGE)).hasValueSatisfying(helper -> assertThat(helper)
                .startsWith("!f() { test \"$1\" = get || exit 0; GH_TOKEN=\"$('" + standIns.gh() + "' auth token --hostname 'github.com' --user 'example-owner')\"")
                .endsWith("exec '" + standIns.gh() + "' auth git-credential get; }; f"));
    }

    private static String checkRun(String workflowRun, String name, String status, String conclusion, String startedAt) {
        return "{\"__typename\":\"CheckRun\",\"name\":\"" + name + "\",\"workflowName\":\"CI\",\"status\":\"" + status
                + "\",\"conclusion\":\"" + conclusion + "\",\"startedAt\":\"" + startedAt
                + "\",\"detailsUrl\":\"https://github.com/hrn/app/actions/runs/" + workflowRun + "/job/7\"}";
    }

    private static String statusContext(String context, String state, String startedAt) {
        return "{\"__typename\":\"StatusContext\",\"context\":\"" + context + "\",\"state\":\"" + state + "\",\"startedAt\":\"" + startedAt + "\"}";
    }

    private Mergeability mergeabilityWith(String mergeable) throws IOException {
        standIns.answering("pr-view", OPEN_DRAFT.replace("\"mergedAt\":null", "\"mergedAt\":null,\"mergeable\":" + mergeable));
        return forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 7)).mergeability();
    }

    private HeadChecks checksWith(String rollup) throws IOException {
        standIns.answering("pr-view", OPEN_DRAFT.replace("\"mergedAt\":null", "\"mergedAt\":null,\"statusCheckRollup\":" + rollup));
        return forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 7)).checks();
    }
}
