package io.github.ythibos.edi.application.dispatch;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;

@Component
public class ResumeNotes {

    private static final int LONGEST_STATUS = 160;

    private final Git git;
    private final WorkersCopies copies;
    private final InboxStore inbox;
    private final DecisionStore decisions;
    private final TransactionTemplate transaction;

    public ResumeNotes(Git git, WorkersCopies copies, InboxStore inbox, DecisionStore decisions, TransactionTemplate transaction) {
        this.git = git;
        this.copies = copies;
        this.inbox = inbox;
        this.decisions = decisions;
        this.transaction = transaction;
    }

    public String noteFor(Worker earlier, WorkersCopy copy, String because) {
        TaskId task = earlier.id().task();
        return OperationalText.marked("resumed after " + because + ": your copy is on " + copy.branch() + " at " + headOf(copy) + "; your last status was "
                + lastStatusOf(earlier) + "; answered since you started: " + answeredFor(task) + "; run edi inbox first, then carry on with the task");
    }

    String headOf(WorkersCopy copy) {
        try {
            return git.summaryOf(copy.projectClone(), copies.headOf(copy));
        } catch (ProgramFailure unreadable) {
            return "an unreadable head";
        }
    }

    private static String lastStatusOf(Worker earlier) {
        String status = statusOf(earlier).replace('\n', ' ');
        return status.length() <= LONGEST_STATUS ? status : status.substring(0, LONGEST_STATUS) + "...";
    }

    static String statusOf(Worker earlier) {
        if (earlier.lastStatus() == null) {
            return "none";
        }
        return earlier.lastStatus().report().state().word() + ": " + earlier.lastStatus().report().text();
    }

    String answeredFor(TaskId task) {
        List<String> answered = transaction.execute(_ -> {
            List<String> found = new ArrayList<>(inbox.resolvingOf(task).stream().map(InboxMessage::resolves).map(Object::toString).toList());
            decisions.everyOneOfTask(task).stream().filter(decision -> !decision.isOpen()).map(Decision::number).map(Object::toString).forEach(found::add);
            return found;
        });
        return answered.isEmpty() ? "nothing" : String.join(", ", answered);
    }
}
