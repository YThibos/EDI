package io.github.ythibos.edi.web.statusline;

import java.nio.file.Path;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.primary.PrimarySessions;
import io.github.ythibos.edi.application.statusline.DrawStatusLine;
import io.github.ythibos.edi.application.statusline.StatusLine;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.statusline.ClaudeSessionStatus;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.web.access.Caller;
import tools.jackson.databind.JsonNode;

@RestController
class StatusLineController {

    private final DrawStatusLine statusLines;
    private final PrimarySessions primarySessions;

    StatusLineController(DrawStatusLine statusLines, PrimarySessions primarySessions) {
        this.statusLines = statusLines;
        this.primarySessions = primarySessions;
    }

    @PostMapping("/api/statusline")
    StatusLine line(@RequestBody JsonNode payload, Caller caller) {
        caller.requireThePrimaryOrAWorker("A session's status line");
        ClaudeSessionStatus session = StatusLinePayload.sessionIn(payload);
        Path workingDirectory = StatusLinePayload.workingDirectoryIn(payload);
        if (caller instanceof Caller.WorkerCaller(WorkerId worker)) {
            return statusLines.forAWorker(worker, session, workingDirectory);
        }
        return isAStandbySessions(payload, caller)
                ? statusLines.forAStandbySession(session, workingDirectory)
                : statusLines.forThePrimary(session, workingDirectory);
    }

    private boolean isAStandbySessions(JsonNode payload, Caller caller) {
        return !(caller instanceof Caller.Terminal)
                && StatusLinePayload.claudeSessionIn(payload).map(primarySessions::standingOf).filter(Standing.STANDBY::equals).isPresent();
    }
}
