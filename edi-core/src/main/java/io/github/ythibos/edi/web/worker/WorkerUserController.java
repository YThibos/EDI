package io.github.ythibos.edi.web.worker;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.worker.WorkerUserQuery;
import io.github.ythibos.edi.application.worker.WorkerUserReport;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class WorkerUserController {

    private final WorkerUserQuery workerUser;

    WorkerUserController(WorkerUserQuery workerUser) {
        this.workerUser = workerUser;
    }

    @GetMapping("/api/workers/user")
    WorkerUserReport user(Caller caller) {
        caller.requireTheHomeToken("edi health");
        return workerUser.current();
    }
}
