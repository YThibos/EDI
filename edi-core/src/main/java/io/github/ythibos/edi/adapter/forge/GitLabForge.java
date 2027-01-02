package io.github.ythibos.edi.adapter.forge;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.application.port.Forge;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.FailedCheckLog;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.LabelChange;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestReading;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.rule.Rule;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class GitLabForge implements Forge {

    private static final String PASSED_PIPELINE = "success";
    private static final String FAILED_PIPELINE = "failed";
    private static final String SKIPPED_PIPELINE = "skipped";
    private static final String CONFLICT = "conflict";
    private static final Pattern DRAFT_MARK = Pattern.compile("^(?:\\s*(?:draft:|\\[draft]|\\(draft\\)))+\\s*", Pattern.CASE_INSENSITIVE);
    private static final Set<String> UNSETTLED_MERGE_STATUSES = Set.of("", "unchecked", "checking", "preparing", "approvals_syncing");
    private static final int REQUESTS_PER_PAGE = 100;

    private final ForgeCalls calls;
    private final JsonMapper json;

    public GitLabForge(ForgeCalls calls, JsonMapper json) {
        this.calls = calls;
        this.json = json;
    }

    @Override
    public ForgeKind kind() {
        return ForgeKind.GITLAB;
    }

    @Override
    public List<MergeRequestView> mergeRequestsFrom(RegisteredForge forge, BranchName branch) {
        String listed = calls.run(ForgeCommand.GLAB_MR_LIST,
                List.of("-R", forge.repository().url(), "--source-branch", branch.toString(), "--all", "-F", "json"), Map.of(), null);
        return StreamSupport.stream(json.readTree(listed).spliterator(), false)
                .map(request -> viewOf(forge, request))
                .map(request -> withTheChecksOnItsHead(forge, request))
                .toList();
    }

    @Override
    public List<OpenIssue> openIssues(RegisteredForge forge) {
        return List.of();
    }

    @Override
    public Optional<String> bodyOfTheIssueKeyed(RegisteredForge forge, WorkKey key) {
        return Optional.empty();
    }

    @Override
    public List<MergeRequestView> openMergeRequests(RegisteredForge forge) {
        List<MergeRequestView> open = new ArrayList<>();
        List<MergeRequestView> page;
        int number = 0;
        do {
            page = openPage(forge, ++number);
            open.addAll(page);
        } while (page.size() == REQUESTS_PER_PAGE);
        return List.copyOf(open);
    }

    @Override
    public Issue issue(RegisteredForge forge, int number) {
        JsonNode issue = json.readTree(calls.run(ForgeCommand.GLAB_ISSUE_VIEW,
                List.of(String.valueOf(number), "-R", forge.repository().url(), "-F", "json"), Map.of(), null));
        return GitLabReadings.issueIn(issue, notesOn(forge, "issues/" + number));
    }

    @Override
    public MergeRequestReading read(RegisteredForge forge, MergeRequestAddress address) {
        JsonNode request = shown(forge, address);
        return new MergeRequestReading(viewOf(forge, request), GitLabReadings.authorOf(request), textIn(request), GitLabReadings.checksOn(request),
                GitLabReadings.remarksIn(notesOn(forge, "merge_requests/" + address.number())));
    }

    @Override
    public List<FailedCheckLog> failedLogsOn(RegisteredForge forge, MergeRequestAddress address) {
        JsonNode pipeline = shown(forge, address).path("head_pipeline").path("id");
        return pipeline.isNumber()
                ? everyEntryAt(forge, "pipelines/" + pipeline.asLong() + "/jobs?scope=failed").stream().map(job -> failedLogOf(forge, job)).toList()
                : List.of();
    }

    @Override
    public MergeRequestView view(RegisteredForge forge, MergeRequestAddress address) {
        return viewOf(forge, shown(forge, address));
    }

    @Override
    public MergeRequestView openDraft(RegisteredForge forge, DraftProposal proposal) {
        requireTheBoundAccount(forge);
        List<String> arguments = new ArrayList<>(List.of("-R", forge.repository().url(), "--draft",
                "--source-branch", proposal.branch().toString(), "--target-branch", proposal.base().name(),
                "--title", proposal.title(), "--description", proposal.description()));
        proposal.releaseLabel().ifPresent(label -> arguments.addAll(List.of("--label", label)));
        arguments.add("--yes");
        calls.run(ForgeCommand.GLAB_MR_CREATE, arguments, Map.of(), null);
        return MergeRequestView.openAmong(mergeRequestsFrom(forge, proposal.branch()))
                .orElseThrow(() -> new ProgramFailure("glab opened no merge request from " + proposal.branch() + " on " + forge.repository() + "."));
    }

    @Override
    public void markReady(RegisteredForge forge, MergeRequestAddress address) {
        requireTheBoundAccount(forge);
        calls.run(ForgeCommand.GLAB_MR_UPDATE, List.of(String.valueOf(address.number()), "-R", forge.repository().url(), "--ready", "--yes"), Map.of(),
                null);
    }

    @Override
    public RequestText textOf(RegisteredForge forge, MergeRequestAddress address) {
        return textIn(shown(forge, address));
    }

    @Override
    public void update(RegisteredForge forge, MergeRequestView open, RequestText text, LabelChange labels) {
        requireTheBoundAccount(forge);
        List<String> arguments = new ArrayList<>(List.of(String.valueOf(open.address().number()), "-R", forge.repository().url()));
        if (open.draft()) {
            arguments.add("--draft");
        }
        arguments.addAll(List.of("--title", text.title(), "--description", text.description()));
        labels.added().forEach(label -> arguments.addAll(List.of("--label", label)));
        labels.removed().forEach(label -> arguments.addAll(List.of("--unlabel", label)));
        arguments.add("--yes");
        calls.run(ForgeCommand.GLAB_MR_UPDATE, arguments, Map.of(), null);
    }

    @Override
    public void requireTheBoundAccount(RegisteredForge forge) {
        String user = calls.run(ForgeCommand.GLAB_API_USER, List.of("--hostname", forge.repository().host()), Map.of(), null);
        String loggedIn = json.readTree(user).path("username").asString("");
        if (!forge.account().equals(loggedIn)) {
            throw new Refusal(Rule.FORGE_ACCOUNT, "glab is logged in to " + forge.repository().host() + " as " + (loggedIn.isEmpty() ? "nobody" : loggedIn)
                    + ", but " + forge.repository() + " is bound to " + forge.account() + "; log that account in with glab auth login first.");
        }
    }

    @Override
    public boolean mayChangeWorkflows(RegisteredForge forge) {
        return true;
    }

    @Override
    public Optional<String> credentialHelperFor(RegisteredForge forge) {
        return Optional.empty();
    }

    private JsonNode shown(RegisteredForge forge, MergeRequestAddress address) {
        return json.readTree(calls.run(ForgeCommand.GLAB_MR_VIEW,
                List.of(String.valueOf(address.number()), "-R", forge.repository().url(), "-F", "json"), Map.of(), null));
    }

    private List<JsonNode> notesOn(RegisteredForge forge, String discussed) {
        return everyEntryAt(forge, discussed + "/notes");
    }

    private FailedCheckLog failedLogOf(RegisteredForge forge, JsonNode job) {
        return JobLog.of(GitLabReadings.checkIn(job), () -> readAt(forge, "jobs/" + job.path("id").asLong() + "/trace"));
    }

    private List<JsonNode> everyEntryAt(RegisteredForge forge, String endpoint) {
        return Pages.everyEntry(number -> json.readTree(readAt(forge, Pages.numbered(endpoint, number))));
    }

    private String readAt(RegisteredForge forge, String endpoint) {
        String project = "projects/" + URLEncoder.encode(forge.repository().path(), StandardCharsets.UTF_8) + "/";
        return calls.run(ForgeCommand.GLAB_API_GET, List.of("--hostname", forge.repository().host(), project + endpoint), Map.of(), null);
    }

    private static RequestText textIn(JsonNode request) {
        return new RequestText(withoutTheDraftMark(request.path("title").asString("")), request.path("description").asString(""));
    }

    private static String withoutTheDraftMark(String title) {
        return DRAFT_MARK.matcher(title).replaceFirst("");
    }

    private List<MergeRequestView> openPage(RegisteredForge forge, int number) {
        String listed = calls.run(ForgeCommand.GLAB_MR_LIST, List.of("-R", forge.repository().url(), "-F", "json",
                "--per-page", String.valueOf(REQUESTS_PER_PAGE), "--page", String.valueOf(number)), Map.of(), null);
        return StreamSupport.stream(json.readTree(listed).spliterator(), false).map(request -> viewOf(forge, request)).toList();
    }

    private MergeRequestView withTheChecksOnItsHead(RegisteredForge forge, MergeRequestView listed) {
        return listed.state() == MergeRequestState.OPEN ? view(forge, listed.address()) : listed;
    }

    private static MergeRequestView viewOf(RegisteredForge forge, JsonNode request) {
        MergeRequestAddress address = new MergeRequestAddress(forge.repository(), request.path("iid").asInt());
        if (!address.url().equalsIgnoreCase(request.path("web_url").asString(""))) {
            throw new ProgramFailure("glab answered with " + request.path("web_url").asString("") + ", which is not " + address + ".");
        }
        MergeRequestState state = stateOf(request.path("state").asString(""));
        return new MergeRequestView(
                address,
                state,
                request.path("draft").asBoolean(request.path("work_in_progress").asBoolean(false)),
                request.path("source_branch").asString(null),
                request.path("target_branch").asString(null),
                request.path("sha").asString(null),
                checksOn(request),
                mergeabilityOf(request),
                state == MergeRequestState.MERGED ? landedCommitOf(request) : null,
                state == MergeRequestState.MERGED ? mergedAtOf(address, request) : null,
                labelsOf(request));
    }

    private static HeadChecks checksOn(JsonNode request) {
        return switch (request.path("head_pipeline").path("status").asString("")) {
            case PASSED_PIPELINE -> HeadChecks.PASSED;
            case FAILED_PIPELINE -> HeadChecks.FAILED;
            case SKIPPED_PIPELINE -> HeadChecks.SKIPPED;
            default -> HeadChecks.UNDECIDED;
        };
    }

    private static List<String> labelsOf(JsonNode request) {
        return StreamSupport.stream(request.path("labels").spliterator(), false).map(label -> label.asString("")).toList();
    }

    private static Mergeability mergeabilityOf(JsonNode request) {
        String status = request.path("detailed_merge_status").asString("");
        if (request.path("has_conflicts").asBoolean(false) || CONFLICT.equals(status)) {
            return Mergeability.CONFLICTING;
        }
        return UNSETTLED_MERGE_STATUSES.contains(status) ? Mergeability.UNDECIDED : Mergeability.MERGEABLE;
    }

    private static MergeRequestState stateOf(String word) {
        return switch (word) {
            case "opened", "locked" -> MergeRequestState.OPEN;
            case "merged" -> MergeRequestState.MERGED;
            case "closed" -> MergeRequestState.CLOSED;
            default -> throw new ProgramFailure("glab reported a merge request in the unknown state " + word + ".");
        };
    }

    private static String landedCommitOf(JsonNode request) {
        return Stream.of("merge_commit_sha", "squash_commit_sha", "sha")
                .map(field -> request.path(field).asString(""))
                .filter(commit -> !commit.isBlank())
                .findFirst()
                .orElse(null);
    }

    private static Instant mergedAtOf(MergeRequestAddress address, JsonNode request) {
        String moment = request.path("merged_at").asString("");
        try {
            return Instant.parse(moment);
        } catch (DateTimeParseException unreadable) {
            throw new ProgramFailure("glab shows " + address + " merged without a readable merged_at: '" + moment + "'.");
        }
    }
}
