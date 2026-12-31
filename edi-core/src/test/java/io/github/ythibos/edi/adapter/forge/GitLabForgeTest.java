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
import io.github.ythibos.edi.domain.Refusal;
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
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.testing.ForgeStandIns;
import tools.jackson.databind.json.JsonMapper;

class GitLabForgeTest {

    private static final RegisteredForge FORGE = new RegisteredForge(ForgeRepository.registered(ForgeKind.GITLAB, "forge.example.org", "team/harness"),
            "example-owner");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String REQUEST = """
            {"iid":5,"web_url":"https://forge.example.org/team/harness/-/merge_requests/5","state":"%s","draft":true,
             "source_branch":"feature/HRN-3","target_branch":"main","sha":"2222","merge_commit_sha":%s,"squash_commit_sha":%s,
             "merged_at":%s}""";
    private static final String MERGED_AT = "\"2026-10-21T12:37:04.512Z\"";

    @TempDir
    private Path directory;

    private ForgeStandIns standIns;
    private GitLabForge forge;

    @BeforeEach
    void installTheStandIns() throws IOException {
        standIns = ForgeStandIns.in(directory.resolve("tools"));
        forge = new GitLabForge(new ForgeCalls(new ExternalPrograms(), standIns.gh(), standIns.glab()), new JsonMapper());
    }

    @Test
    void readsTheTitleAndDescriptionOfAMergeRequest() throws IOException {
        standIns.answering("mr-view", "{\"iid\":5,\"title\":\"HRN-3 Fit the lamp\",\"description\":\"Fits the lamp.\"}");

        RequestText text = forge.textOf(FORGE, new MergeRequestAddress(FORGE.repository(), 5));

        assertThat(text).isEqualTo(new RequestText("HRN-3 Fit the lamp", "Fits the lamp."));
        assertThat(standIns.calls()).last().asString().startsWith("mr view 5 -R ").endsWith(" -F json");
    }

    @Test
    void findsTheOpenMergeRequestOfABranchByTheProjectsUrlWithTheChecksItsViewShows() throws IOException {
        standIns.answering("mr-list", "[" + REQUEST.formatted("opened", "null", "null", "null") + "]")
                .answering("mr-view", withAHeadPipeline(REQUEST.formatted("opened", "null", "null", "null"), "success"));

        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).containsExactly(new MergeRequestView(new MergeRequestAddress(FORGE.repository(), 5), MergeRequestState.OPEN, true,
                "feature/HRN-3", "main", "2222", HeadChecks.PASSED, Mergeability.UNDECIDED, null, null, List.of()));
        assertThat(standIns.calls()).containsExactly("mr list -R https://forge.example.org/team/harness --source-branch feature/HRN-3 --all -F json",
                "mr view 5 -R https://forge.example.org/team/harness -F json");
    }

    @Test
    void readsTheChecksOnTheHeadFromItsPipeline() throws IOException {
        assertThat(checksWithAPipeline("success")).isEqualTo(HeadChecks.PASSED);
        assertThat(checksWithAPipeline("failed")).isEqualTo(HeadChecks.FAILED);
        assertThat(checksWithAPipeline("skipped")).isEqualTo(HeadChecks.SKIPPED);
        assertThat(checksWithAPipeline("canceled")).isEqualTo(HeadChecks.UNDECIDED);
        assertThat(checksWithAPipeline("running")).isEqualTo(HeadChecks.UNDECIDED);

        standIns.answering("mr-view", REQUEST.formatted("opened", "null", "null", "null"));
        assertThat(forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 5)).checks()).as("no pipeline on the head")
                .isEqualTo(HeadChecks.UNDECIDED);
    }

    @Test
    void readsWhetherTheMergeRequestConflictsWithItsTarget() throws IOException {
        assertThat(mergeabilityWith("\"has_conflicts\":false,\"detailed_merge_status\":\"mergeable\"")).isEqualTo(Mergeability.MERGEABLE);
        assertThat(mergeabilityWith("\"has_conflicts\":false,\"detailed_merge_status\":\"not_approved\"")).as("blocked for another reason")
                .isEqualTo(Mergeability.MERGEABLE);
        assertThat(mergeabilityWith("\"has_conflicts\":true,\"detailed_merge_status\":\"broken_status\"")).isEqualTo(Mergeability.CONFLICTING);
        assertThat(mergeabilityWith("\"has_conflicts\":false,\"detailed_merge_status\":\"conflict\"")).isEqualTo(Mergeability.CONFLICTING);
        assertThat(mergeabilityWith("\"has_conflicts\":false,\"detailed_merge_status\":\"checking\"")).as("not checked yet")
                .isEqualTo(Mergeability.UNDECIDED);
        assertThat(mergeabilityWith("\"has_conflicts\":false")).as("no detailed status").isEqualTo(Mergeability.UNDECIDED);
    }

    @Test
    void listsTheClosedAndMergedRequestsOfABranchWithTheMergeReadAsLandedAndTimed() throws IOException {
        String closed = REQUEST.formatted("closed", "null", "null", "null").replace("\"iid\":5", "\"iid\":6")
                .replace("merge_requests/5", "merge_requests/6");
        standIns.answering("mr-list", "[" + closed + "," + REQUEST.formatted("merged", "\"4444\"", "null", MERGED_AT) + "]");

        List<MergeRequestView> listed = forge.mergeRequestsFrom(FORGE, BRANCH);
        MergeRequestView merged = listed.getLast();

        assertThat(listed).extracting(MergeRequestView::state).containsExactly(MergeRequestState.CLOSED, MergeRequestState.MERGED);
        assertThat(merged.address().number()).isEqualTo(5);
        assertThat(merged.landedCommit()).isEqualTo("4444");
        assertThat(merged.mergedAt()).isEqualTo(Instant.parse("2026-10-21T12:37:04.512Z"));

        standIns.answering("mr-list", "[]");
        assertThat(forge.mergeRequestsFrom(FORGE, BRANCH)).isEmpty();
    }

    @Test
    void failsOnAMergedRequestWithoutAReadableMergeTime() throws IOException {
        MergeRequestAddress address = new MergeRequestAddress(FORGE.repository(), 5);

        standIns.answering("mr-view", REQUEST.formatted("merged", "\"4444\"", "null", "null"));
        assertThatThrownBy(() -> forge.view(FORGE, address)).isInstanceOf(ProgramFailure.class)
                .hasMessage("glab shows " + address + " merged without a readable merged_at: ''.");

        standIns.answering("mr-list", "[" + REQUEST.formatted("merged", "\"4444\"", "null", "\"yesterday\"") + "]");
        assertThatThrownBy(() -> forge.mergeRequestsFrom(FORGE, BRANCH)).isInstanceOf(ProgramFailure.class)
                .hasMessage("glab shows " + address + " merged without a readable merged_at: 'yesterday'.");
    }

    @Test
    void readsEachStateAndTheCommitAMergeLanded() throws IOException {
        MergeRequestAddress address = new MergeRequestAddress(FORGE.repository(), 5);

        standIns.answering("mr-view", REQUEST.formatted("locked", "null", "null", "null"));
        assertThat(forge.view(FORGE, address).state()).isEqualTo(MergeRequestState.OPEN);
        standIns.answering("mr-view", REQUEST.formatted("closed", "null", "null", "null"));
        assertThat(forge.view(FORGE, address).state()).isEqualTo(MergeRequestState.CLOSED);
        standIns.answering("mr-view", REQUEST.formatted("merged", "\"4444\"", "\"5555\"", MERGED_AT));
        assertThat(forge.view(FORGE, address).landedCommit()).isEqualTo("4444");
        standIns.answering("mr-view", REQUEST.formatted("merged", "null", "\"5555\"", MERGED_AT));
        assertThat(forge.view(FORGE, address).landedCommit()).isEqualTo("5555");
        standIns.answering("mr-view", REQUEST.formatted("merged", "null", "null", MERGED_AT));
        assertThat(forge.view(FORGE, address).landedCommit()).as("a fast-forward merge lands the head itself").isEqualTo("2222");
    }

    @Test
    void opensADraftOnlyAsTheBoundAccount() throws IOException {
        standIns.answering("api-user", "{\"username\":\"someone-else\"}");
        DraftProposal proposal = DraftProposal.forWork(BRANCH, new BaseBranch("main"), "Fit the lamp", "The brass lamp.");

        assertThatThrownBy(() -> forge.openDraft(FORGE, proposal)).isInstanceOf(Refusal.class)
                .hasMessageContaining("glab is logged in to forge.example.org as someone-else, but https://forge.example.org/team/harness is bound to example-owner");
        assertThat(standIns.calls()).noneMatch(call -> call.startsWith("mr create"));

        standIns.answering("api-user", "{\"username\":\"example-owner\"}").answering("mr-list", "[" + REQUEST.formatted("opened", "null", "null", "null") + "]")
                .answering("mr-view", REQUEST.formatted("opened", "null", "null", "null"));
        assertThat(forge.openDraft(FORGE, proposal).draft()).isTrue();
        assertThat(standIns.calls()).contains("mr create -R https://forge.example.org/team/harness --draft --source-branch feature/HRN-3"
                + " --target-branch main --title HRN-3 Fit the lamp --description The brass lamp. --yes");
    }

    @Test
    void updatesTheTitleAndDescriptionOfAMergeRequestOnlyAsTheBoundAccountKeepingADraftADraft() throws IOException {
        MergeRequestView draft = openRequest(true);
        RequestText text = new RequestText("HRN-3 Fit the lamp", "The brass lamp.");
        standIns.answering("api-user", "{\"username\":\"someone-else\"}");

        assertThatThrownBy(() -> forge.update(FORGE, draft, text, LabelChange.NONE)).isInstanceOf(Refusal.class)
                .hasMessageContaining("glab is logged in to forge.example.org as someone-else");
        assertThat(standIns.calls()).noneMatch(call -> call.startsWith("mr update"));

        standIns.answering("api-user", "{\"username\":\"example-owner\"}");
        forge.update(FORGE, draft, text, LabelChange.NONE);
        assertThat(standIns.calls()).last().isEqualTo("mr update 5 -R https://forge.example.org/team/harness --draft --title HRN-3 Fit the lamp"
                + " --description The brass lamp. --yes");
        forge.update(FORGE, openRequest(false), text, LabelChange.NONE);
        assertThat(standIns.calls()).last().isEqualTo("mr update 5 -R https://forge.example.org/team/harness --title HRN-3 Fit the lamp"
                + " --description The brass lamp. --yes");
    }

    @Test
    void readsTheTitleOfADraftWithoutTheMarkThatHoldsItsDraftState() throws IOException {
        for (String title : List.of("Draft: HRN-3 Fit the lamp", "[Draft] HRN-3 Fit the lamp", "(draft) Draft: HRN-3 Fit the lamp")) {
            standIns.answering("mr-view", "{\"iid\":5,\"title\":\"" + title + "\",\"description\":\"\"}");

            assertThat(forge.textOf(FORGE, new MergeRequestAddress(FORGE.repository(), 5)).title()).as(title).isEqualTo("HRN-3 Fit the lamp");
        }
    }

    @Test
    void readsTheLabelsOfAMergeRequest() throws IOException {
        standIns.answering("mr-view", REQUEST.formatted("opened", "null", "null", "null").replace("\"sha\":\"2222\"",
                "\"sha\":\"2222\",\"labels\":[\"release::patch\",\"lamps\"]"));

        assertThat(forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 5)).labels()).containsExactly("release::patch", "lamps");
    }

    @Test
    void opensADraftWithItsReleaseLabelAndChangesTheLabelsWithTheText() throws IOException {
        standIns.answering("api-user", "{\"username\":\"example-owner\"}").answering("mr-list", "[" + REQUEST.formatted("opened", "null", "null", "null") + "]")
                .answering("mr-view", REQUEST.formatted("opened", "null", "null", "null"));
        DraftProposal proposal = DraftProposal.forWork(BRANCH, new BaseBranch("main"), "Fit the lamp", "The brass lamp.");

        forge.openDraft(FORGE, proposal.carrying(Optional.of("release::patch")));
        forge.update(FORGE, openRequest(false), proposal.text(), new LabelChange(List.of("release::minor"), List.of("release::patch")));

        assertThat(standIns.calls()).contains("mr create -R https://forge.example.org/team/harness --draft --source-branch feature/HRN-3"
                        + " --target-branch main --title HRN-3 Fit the lamp --description The brass lamp. --label release::patch --yes")
                .last().isEqualTo("mr update 5 -R https://forge.example.org/team/harness --title HRN-3 Fit the lamp"
                        + " --description The brass lamp. --label release::minor --unlabel release::patch --yes");
    }

    @Test
    void marksAMergeRequestReadyForReviewOnlyAsTheBoundAccount() throws IOException {
        MergeRequestAddress address = new MergeRequestAddress(FORGE.repository(), 5);
        standIns.answering("api-user", "{\"username\":\"someone-else\"}");

        assertThatThrownBy(() -> forge.markReady(FORGE, address)).isInstanceOf(Refusal.class)
                .hasMessageContaining("glab is logged in to forge.example.org as someone-else");
        assertThat(standIns.calls()).noneMatch(call -> call.startsWith("mr update"));

        standIns.answering("api-user", "{\"username\":\"example-owner\"}");
        forge.markReady(FORGE, address);
        assertThat(standIns.calls()).last().isEqualTo("mr update 5 -R https://forge.example.org/team/harness --ready --yes");
    }

    private static MergeRequestView openRequest(boolean draft) {
        return new MergeRequestView(new MergeRequestAddress(FORGE.repository(), 5), MergeRequestState.OPEN, draft, "feature/HRN-3", "main", "2222",
                HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null, List.of());
    }

    @Test
    void requiresTheBoundAccountToBeTheOneGlabIsLoggedInAs() throws IOException {
        standIns.answering("api-user", "{\"username\":\"someone-else\"}");
        assertThatThrownBy(() -> forge.requireTheBoundAccount(FORGE)).isInstanceOf(Refusal.class)
                .hasMessageContaining("glab is logged in to forge.example.org as someone-else");

        standIns.answering("api-user", "{\"username\":\"example-owner\"}");
        forge.requireTheBoundAccount(FORGE);
        assertThat(standIns.calls()).last().isEqualTo("api user --hostname forge.example.org");
    }

    @Test
    void neitherNeedsAWorkflowScopeNorBindsGitTransport() {
        assertThat(forge.mayChangeWorkflows(FORGE)).isTrue();
        assertThat(forge.credentialHelperFor(FORGE)).isEmpty();
    }

    private Mergeability mergeabilityWith(String fields) throws IOException {
        standIns.answering("mr-view", REQUEST.formatted("opened", "null", "null", "null").replace("\"sha\":\"2222\"", "\"sha\":\"2222\"," + fields));
        return forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 5)).mergeability();
    }

    private HeadChecks checksWithAPipeline(String status) throws IOException {
        standIns.answering("mr-view", withAHeadPipeline(REQUEST.formatted("opened", "null", "null", "null"), status));
        return forge.view(FORGE, new MergeRequestAddress(FORGE.repository(), 5)).checks();
    }

    private static String withAHeadPipeline(String request, String status) {
        return request.replace("\"sha\":\"2222\"", "\"sha\":\"2222\",\"head_pipeline\":{\"status\":\"" + status + "\"}");
    }
}
