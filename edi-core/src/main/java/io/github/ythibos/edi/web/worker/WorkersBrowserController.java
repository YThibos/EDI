package io.github.ythibos.edi.web.worker;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.worker.WorkersBrowserQuery;
import io.github.ythibos.edi.application.worker.WorkersBrowserReport;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class WorkersBrowserController {

    private final WorkersBrowserQuery workersBrowser;

    WorkersBrowserController(WorkersBrowserQuery workersBrowser) {
        this.workersBrowser = workersBrowser;
    }

    @GetMapping("/api/workers/browser")
    WorkersBrowserReport browser(Caller caller) {
        caller.requireTheHomeToken("edi health");
        return workersBrowser.current();
    }
}
