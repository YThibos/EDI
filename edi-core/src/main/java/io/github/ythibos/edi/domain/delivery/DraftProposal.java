package io.github.ythibos.edi.domain.delivery;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.publish.AgentAttribution;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;

public record DraftProposal(BranchName branch, BaseBranch base, String title, String description, Optional<String> releaseLabel) {

    public DraftProposal {
        Objects.requireNonNull(branch, "A draft is opened from a branch.");
        Objects.requireNonNull(base, () -> "The draft of " + branch + " targets a base branch.");
        title = Objects.requireNonNullElse(title, "").strip();
        description = Objects.requireNonNullElse(description, "").strip();
        String key = branch.workKey().toString();
        if (!title.startsWith(key + " ") || title.lines().count() != 1) {
            throw new IllegalArgumentException("A draft's title is one line that starts with its work key " + key + ": " + title);
        }
        AgentAttribution.firstIn(description).ifPresent(line -> {
            throw new IllegalArgumentException("A draft's description names no agent or tool as its author, so it never carries \"" + line + "\".");
        });
    }

    public static DraftProposal forWork(BranchName branch, BaseBranch base, String taskTitle, String description) {
        return new DraftProposal(branch, base, titleOf(branch, taskTitle), description, Optional.empty());
    }

    public static String titleOf(BranchName branch, String taskTitle) {
        return branch.workKey() + " " + withoutItsLeadingKey(branch, taskTitle.strip());
    }

    public DraftProposal carrying(Optional<String> label) {
        return new DraftProposal(branch, base, title, description, label);
    }

    public RequestText text() {
        return new RequestText(title, description);
    }

    private static String withoutItsLeadingKey(BranchName branch, String taskTitle) {
        return Pattern.compile("^(?:" + Pattern.quote(branch.workKey().toString()) + "(?!\\w)[\\s:-]*)+", Pattern.CASE_INSENSITIVE)
                .matcher(taskTitle).replaceFirst("");
    }
}
