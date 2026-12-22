package io.github.ythibos.edi.application.statusline;

import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.application.primary.PrimaryWaitQuery;
import io.github.ythibos.edi.domain.statusline.ClaudeSessionStatus;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Service
public class DrawStatusLine {

    private final StatusLineReadings readings;
    private final Git git;
    private final PrimaryWaitQuery waits;

    public DrawStatusLine(StatusLineReadings readings, Git git, PrimaryWaitQuery waits) {
        this.readings = readings;
        this.git = git;
        this.waits = waits;
    }

    public StatusLine forThePrimary(ClaudeSessionStatus session, Path workingDirectory) {
        readings.keepTheUsageIn(session);
        return withThePrimarysWait(session, workingDirectory);
    }

    public StatusLine forAStandbySession(ClaudeSessionStatus session, Path workingDirectory) {
        return withThePrimarysWait(session, workingDirectory);
    }

    public StatusLine forAWorker(WorkerId worker, ClaudeSessionStatus session, Path workingDirectory) {
        readings.keepTheContextOf(worker, session);
        return new StatusLine(session, git.checkedOutBranchAt(workingDirectory), Optional.empty());
    }

    private StatusLine withThePrimarysWait(ClaudeSessionStatus session, Path workingDirectory) {
        return new StatusLine(session, git.checkedOutBranchAt(workingDirectory), Optional.of(waits.current()));
    }
}
