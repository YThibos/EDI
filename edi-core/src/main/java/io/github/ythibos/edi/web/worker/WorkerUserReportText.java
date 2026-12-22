package io.github.ythibos.edi.web.worker;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.machine.OperatingSystemAccounts;
import io.github.ythibos.edi.application.worker.WorkerUserReport;
import io.github.ythibos.edi.application.worker.WorkerUserReport.NamedAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class WorkerUserReportText implements TextPresenter<WorkerUserReport> {

    @Override
    public Class<WorkerUserReport> presents() {
        return WorkerUserReport.class;
    }

    @Override
    public String text(WorkerUserReport report) {
        return report.account().map(named -> accountOf(report.owner(), named) + launchOf(report.owner())).orElseGet(() -> unnamedFor(report.owner()));
    }

    private static String unnamedFor(String owner) {
        return "Workers launch as the same user as the core, " + owner + ": the machine profile names no worker user under workers.user.\n";
    }

    private static String accountOf(String owner, NamedAccount named) {
        WorkerAccountState state = named.state();
        return "Worker user " + named.account().user() + ": " + (state.userExists() ? "present" : "missing") + ".\n"
                + "Worker group " + named.account().group() + ": " + groupOf(owner, state) + ".\n"
                + "Workers' service " + OperatingSystemAccounts.WORKERS_SERVICE + ": " + serviceOf(state) + ".\n"
                + (state.isComplete() ? "" : "ops/install.sh sets up what is missing.\n");
    }

    private static String groupOf(String owner, WorkerAccountState state) {
        if (!state.groupExists()) {
            return "missing";
        }
        return state.ownerInGroup() ? "present, and " + owner + " is in it" : "present, but " + owner + " is not in it";
    }

    private static String serviceOf(WorkerAccountState state) {
        if (!state.serviceInstalled()) {
            return "not installed";
        }
        return state.serverRunning() ? "installed, its tmux server running" : "installed, its tmux server not running";
    }

    private static String launchOf(String owner) {
        return "Workers still launch as the same user as the core, " + owner + ".\n";
    }
}
