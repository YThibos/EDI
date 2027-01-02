package io.github.ythibos.edi.testing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Forge;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.FailedCheckLog;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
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
import io.github.ythibos.edi.domain.task.BaseBranch;

public final class FakeForge implements Forge {

    private final ForgeKind kind;
    private final Clock clock;
    private final Map<Integer, MergeRequestView> mergeRequests = new HashMap<>();
    private final Map<String, String> pushedHeads = new HashMap<>();
    private final List<DraftProposal> openedDrafts = new ArrayList<>();
    private final Map<Integer, RequestText> texts = new HashMap<>();
    private final List<MergeRequestAddress> updatedTexts = new ArrayList<>();
    private final List<MergeRequestAddress> markedReady = new ArrayList<>();
    private final Set<MergeRequestAddress> unreachable = new HashSet<>();
    private boolean workflowScope = true;
    private final Map<ForgeRepository, List<OpenIssue>> issues = new HashMap<>();
    private final Map<Integer, Issue> issuesByNumber = new HashMap<>();
    private final Map<MergeRequestAddress, List<FailedCheckLog>> failedLogs = new HashMap<>();
    private final Map<WorkKey, String> issueBodies = new HashMap<>();
    private boolean issuesUnreadable;
    private boolean issueListUnreadable;
    private boolean issueBodiesUnreadable;
    private int issueListings;
    private String loggedIn;
    private int lastNumber;
    private Runnable duringTheNextView = () -> {
    };

    public FakeForge(ForgeKind kind, Clock clock) {
        this.kind = kind;
        this.clock = clock;
    }

    @Override
    public ForgeKind kind() {
        return kind;
    }

    @Override
    public synchronized List<MergeRequestView> mergeRequestsFrom(RegisteredForge forge, BranchName branch) {
        return mergeRequests.values().stream()
                .filter(request -> request.address().repository().equals(forge.repository()))
                .filter(request -> branch.toString().equals(request.sourceBranch()))
                .sorted(Comparator.comparingInt((MergeRequestView request) -> request.address().number()).reversed())
                .toList();
    }

    @Override
    public synchronized List<MergeRequestView> openMergeRequests(RegisteredForge forge) {
        return mergeRequests.values().stream()
                .filter(request -> request.address().repository().equals(forge.repository()))
                .filter(request -> request.state() == MergeRequestState.OPEN)
                .sorted(Comparator.comparingInt((MergeRequestView request) -> request.address().number()).reversed())
                .toList();
    }

    @Override
    public synchronized List<OpenIssue> openIssues(RegisteredForge forge) {
        issueListings++;
        if (issuesUnreadable || issueListUnreadable) {
            throw new ProgramFailure("gh issue list failed: the repository is unreachable");
        }
        return List.copyOf(issues.getOrDefault(forge.repository(), List.of()));
    }

    public synchronized void holdsTheIssue(RegisteredForge forge, OpenIssue issue) {
        issues.computeIfAbsent(forge.repository(), _ -> new ArrayList<>()).add(issue);
    }

    public synchronized int issueListings() {
        return issueListings;
    }

    @Override
    public synchronized Issue issue(RegisteredForge forge, int number) {
        return issuesByNumber.get(number);
    }

    public synchronized void shows(Issue issue) {
        issuesByNumber.put(issue.number(), issue);
    }

    @Override
    public synchronized MergeRequestReading read(RegisteredForge forge, MergeRequestAddress address) {
        return new MergeRequestReading(view(forge, address), forge.account(), textOf(forge, address), List.of(), List.of());
    }

    @Override
    public synchronized List<FailedCheckLog> failedLogsOn(RegisteredForge forge, MergeRequestAddress address) {
        return List.copyOf(failedLogs.getOrDefault(address, List.of()));
    }

    public synchronized void failsOn(MergeRequestAddress address, FailedCheckLog log) {
        failedLogs.computeIfAbsent(address, _ -> new ArrayList<>()).add(log);
    }

    @Override
    public synchronized Optional<String> bodyOfTheIssueKeyed(RegisteredForge forge, WorkKey key) {
        if (issuesUnreadable || issueBodiesUnreadable) {
            throw new ProgramFailure("gh issue list failed: the repository is unreachable");
        }
        return Optional.ofNullable(issueBodies.get(key));
    }

    public synchronized void holdsTheIssueKeyed(WorkKey key, String body) {
        issueBodies.put(key, body);
    }

    public synchronized void listsNoIssues() {
        issueListUnreadable = true;
    }

    public synchronized void showsNoIssueBodies() {
        issueBodiesUnreadable = true;
    }

    public synchronized void answersNoIssues() {
        issuesUnreadable = true;
    }

    public synchronized void answersItsIssuesAgain() {
        issuesUnreadable = false;
        issueListUnreadable = false;
        issueBodiesUnreadable = false;
    }

    @Override
    public synchronized MergeRequestView view(RegisteredForge forge, MergeRequestAddress address) {
        Runnable during = duringTheNextView;
        duringTheNextView = () -> {
        };
        during.run();
        if (unreachable.contains(address)) {
            throw new ProgramFailure("gh pr view " + address.number() + " failed: the repository is unreachable");
        }
        MergeRequestView request = mergeRequests.get(address.number());
        if (request == null || !request.address().equals(address)) {
            throw new IllegalStateException("The fake forge holds no " + address + ".");
        }
        return request;
    }

    @Override
    public synchronized MergeRequestView openDraft(RegisteredForge forge, DraftProposal proposal) {
        openedDrafts.add(proposal);
        MergeRequestView opened = opened(forge, proposal.branch(), proposal.base(), pushedHeads.get(proposal.branch().toString()), true);
        texts.put(opened.address().number(), new RequestText(proposal.title(), proposal.description()));
        return carries(opened.address(), proposal.releaseLabel().stream().toList());
    }

    @Override
    public synchronized void markReady(RegisteredForge forge, MergeRequestAddress address) {
        view(forge, address);
        markedReady.add(address);
        marksReady(address);
    }

    public synchronized List<MergeRequestAddress> markedReady() {
        return List.copyOf(markedReady);
    }

    @Override
    public synchronized RequestText textOf(RegisteredForge forge, MergeRequestAddress address) {
        view(forge, address);
        return texts.getOrDefault(address.number(), new RequestText("", ""));
    }

    @Override
    public synchronized void update(RegisteredForge forge, MergeRequestView open, RequestText text, LabelChange labels) {
        List<String> carried = new ArrayList<>(view(forge, open.address()).labels());
        carried.removeAll(labels.removed());
        carried.addAll(labels.added());
        carries(open.address(), carried);
        updatedTexts.add(open.address());
        texts.put(open.address().number(), text);
    }

    public synchronized List<MergeRequestAddress> updatedTexts() {
        return List.copyOf(updatedTexts);
    }

    public synchronized void describes(MergeRequestAddress address, RequestText text) {
        texts.put(address.number(), text);
    }

    @Override
    public synchronized void requireTheBoundAccount(RegisteredForge forge) {
        if (loggedIn != null && !loggedIn.equals(forge.account())) {
            throw new Refusal(Rule.FORGE_ACCOUNT, "The forge's tool is logged in as " + loggedIn + ", but " + forge.repository() + " is bound to "
                    + forge.account() + ".");
        }
    }

    @Override
    public synchronized boolean mayChangeWorkflows(RegisteredForge forge) {
        return workflowScope;
    }

    @Override
    public Optional<String> credentialHelperFor(RegisteredForge forge) {
        return Optional.empty();
    }

    public synchronized MergeRequestView opensADraft(RegisteredForge forge, BranchName branch, BaseBranch base, String head) {
        return opened(forge, branch, base, head, true);
    }

    public synchronized MergeRequestView opensAReadyMergeRequest(RegisteredForge forge, BranchName branch, BaseBranch base, String head) {
        return opened(forge, branch, base, head, false);
    }

    public synchronized void duringTheNextView(Runnable meanwhile) {
        duringTheNextView = meanwhile;
    }

    public synchronized void pushed(BranchName branch, String head) {
        pushedHeads.put(branch.toString(), head);
    }

    public synchronized MergeRequestView marksReady(MergeRequestAddress address) {
        MergeRequestView request = mergeRequests.get(address.number());
        MergeRequestView ready = new MergeRequestView(address, request.state(), false, request.sourceBranch(), request.targetBranch(),
                request.headCommit(), request.checks(), request.mergeability(), request.landedCommit(), request.mergedAt(), request.labels());
        mergeRequests.put(address.number(), ready);
        return ready;
    }

    public synchronized MergeRequestView putsBackToDraft(MergeRequestAddress address) {
        MergeRequestView request = mergeRequests.get(address.number());
        MergeRequestView draft = new MergeRequestView(address, request.state(), true, request.sourceBranch(), request.targetBranch(),
                request.headCommit(), request.checks(), request.mergeability(), request.landedCommit(), request.mergedAt(), request.labels());
        mergeRequests.put(address.number(), draft);
        return draft;
    }

    public synchronized MergeRequestView carries(MergeRequestAddress address, List<String> labels) {
        MergeRequestView request = mergeRequests.get(address.number());
        MergeRequestView labelled = new MergeRequestView(address, request.state(), request.draft(), request.sourceBranch(), request.targetBranch(),
                request.headCommit(), request.checks(), request.mergeability(), request.landedCommit(), request.mergedAt(), labels);
        mergeRequests.put(address.number(), labelled);
        return labelled;
    }

    public synchronized List<String> labelsOf(MergeRequestAddress address) {
        return mergeRequests.get(address.number()).labels();
    }

    public synchronized void showsTheChecksOf(MergeRequestAddress address, HeadChecks checks) {
        MergeRequestView request = mergeRequests.get(address.number());
        mergeRequests.put(address.number(), new MergeRequestView(address, request.state(), request.draft(), request.sourceBranch(),
                request.targetBranch(), request.headCommit(), checks, request.mergeability(), request.landedCommit(), request.mergedAt(), request.labels()));
    }

    public synchronized void showsTheMergeabilityOf(MergeRequestAddress address, Mergeability mergeability) {
        MergeRequestView request = mergeRequests.get(address.number());
        mergeRequests.put(address.number(), new MergeRequestView(address, request.state(), request.draft(), request.sourceBranch(),
                request.targetBranch(), request.headCommit(), request.checks(), mergeability, request.landedCommit(), request.mergedAt(), request.labels()));
    }

    public synchronized void movesTheHeadOf(MergeRequestAddress address, String head) {
        MergeRequestView request = mergeRequests.get(address.number());
        mergeRequests.put(address.number(), new MergeRequestView(address, request.state(), request.draft(), request.sourceBranch(),
                request.targetBranch(), head, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, request.landedCommit(), request.mergedAt(), request.labels()));
    }

    public synchronized void retargets(MergeRequestAddress address, String targetBranch) {
        MergeRequestView request = mergeRequests.get(address.number());
        mergeRequests.put(address.number(), new MergeRequestView(address, request.state(), request.draft(), request.sourceBranch(), targetBranch,
                request.headCommit(), request.checks(), request.mergeability(), request.landedCommit(), request.mergedAt(), request.labels()));
    }

    public synchronized MergeRequestView merges(MergeRequestAddress address, String landedCommit) {
        return changed(address, MergeRequestState.MERGED, landedCommit, clock.now());
    }

    public synchronized MergeRequestView closes(MergeRequestAddress address) {
        return changed(address, MergeRequestState.CLOSED, null, null);
    }

    public synchronized void cannotShow(MergeRequestAddress address) {
        unreachable.add(address);
    }

    public synchronized void showsAgain(MergeRequestAddress address) {
        unreachable.remove(address);
    }

    public synchronized void withoutTheWorkflowScope() {
        workflowScope = false;
    }

    public synchronized void loggedInAs(String account) {
        loggedIn = account;
    }

    public synchronized List<DraftProposal> openedDrafts() {
        return List.copyOf(openedDrafts);
    }

    private MergeRequestView opened(RegisteredForge forge, BranchName branch, BaseBranch base, String head, boolean draft) {
        MergeRequestAddress address = MergeRequestView.openAmong(mergeRequestsFrom(forge, branch))
                .map(MergeRequestView::address)
                .orElseGet(() -> new MergeRequestAddress(forge.repository(), ++lastNumber));
        MergeRequestView request = new MergeRequestView(address, MergeRequestState.OPEN, draft, branch.toString(), base.name(), head, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null, List.of());
        mergeRequests.put(address.number(), request);
        return request;
    }

    private MergeRequestView changed(MergeRequestAddress address, MergeRequestState state, String landedCommit, Instant mergedAt) {
        MergeRequestView request = mergeRequests.get(address.number());
        MergeRequestView changed = new MergeRequestView(address, state, request.draft(), request.sourceBranch(), request.targetBranch(),
                request.headCommit(), request.checks(), request.mergeability(), landedCommit, mergedAt, request.labels());
        mergeRequests.put(address.number(), changed);
        return changed;
    }
}
