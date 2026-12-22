package io.github.ythibos.edi.web.statusline;

import java.nio.file.Path;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.statusline.DrawStatusLine;
import io.github.ythibos.edi.application.statusline.StatusLine;
import io.github.ythibos.edi.domain.statusline.ClaudeSessionStatus;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.web.access.Caller;
import tools.jackson.databind.JsonNode;

@RestController
class StatusLineController {

    private final DrawStatusLine statusLines;

    StatusLineController(DrawStatusLine statusLines) {
        this.statusLines = statusLines;
    }

    @PostMapping("/api/statusline")
    StatusLine line(@RequestBody JsonNode payload, Caller caller) {
        caller.requireThePrimaryOrAWorker("A session's status line");
        ClaudeSessionStatus session = StatusLinePayload.sessionIn(payload);
        Path workingDirectory = StatusLinePayload.workingDirectoryIn(payload);
        return caller instanceof Caller.WorkerCaller(WorkerId worker)
                ? statusLines.forAWorker(worker, session, workingDirectory)
                : statusLines.forThePrimary(session, workingDirectory);
    }
}
