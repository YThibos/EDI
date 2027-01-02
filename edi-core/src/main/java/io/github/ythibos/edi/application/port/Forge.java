package io.github.ythibos.edi.application.port;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.FailedCheckLog;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.LabelChange;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestReading;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.RequestText;

public interface Forge {

    ForgeKind kind();

    List<MergeRequestView> mergeRequestsFrom(RegisteredForge forge, BranchName branch);

    List<MergeRequestView> openMergeRequests(RegisteredForge forge);

    List<OpenIssue> openIssues(RegisteredForge forge);

    Issue issue(RegisteredForge forge, int number);

    MergeRequestReading read(RegisteredForge forge, MergeRequestAddress address);

    List<FailedCheckLog> failedLogsOn(RegisteredForge forge, MergeRequestAddress address);

    Optional<String> bodyOfTheIssueKeyed(RegisteredForge forge, WorkKey key);

    MergeRequestView view(RegisteredForge forge, MergeRequestAddress address);

    MergeRequestView openDraft(RegisteredForge forge, DraftProposal proposal);

    void markReady(RegisteredForge forge, MergeRequestAddress address);

    RequestText textOf(RegisteredForge forge, MergeRequestAddress address);

    void update(RegisteredForge forge, MergeRequestView open, RequestText text, LabelChange labels);

    void requireTheBoundAccount(RegisteredForge forge);

    boolean mayChangeWorkflows(RegisteredForge forge);

    Optional<String> credentialHelperFor(RegisteredForge forge);
}
