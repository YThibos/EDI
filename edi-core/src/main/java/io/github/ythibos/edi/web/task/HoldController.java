package io.github.ythibos.edi.web.task;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.task.HoldTask;
import io.github.ythibos.edi.application.task.ReleaseTask;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@RestController
@RequestMapping("/api/tasks/{reference}")
class HoldController {

    private final HoldTask holdTask;
    private final ReleaseTask releaseTask;

    HoldController(HoldTask holdTask, ReleaseTask releaseTask) {
        this.holdTask = holdTask;
        this.releaseTask = releaseTask;
    }

    @PostMapping("/hold")
    Confirmation hold(@PathVariable String reference, @RequestBody HoldRequest request, Caller caller) {
        caller.requirePrimary("edi hold");
        HoldKind kind = request.holdKind();
        return new Confirmation.Held(held(TaskReference.parse(reference), kind, request, caller), kind);
    }

    private Task held(TaskReference reference, HoldKind kind, HoldRequest request, Caller caller) {
        return kind == HoldKind.OUTSIDE ? heldOnSomeoneOutside(reference, request, caller) : heldForTheCaptain(reference, kind, request, caller);
    }

    private Task heldOnSomeoneOutside(TaskReference reference, HoldRequest request, Caller caller) {
        if (request.namesADay()) {
            throw new IllegalArgumentException("A wait outside lasts until the captain's word; --until goes with a deferral or an approval.");
        }
        return holdTask.holdOnSomeoneOutside(reference, request.party(), request.why(), caller.actor());
    }

    private Task heldForTheCaptain(TaskReference reference, HoldKind kind, HoldRequest request, Caller caller) {
        if (request.namesAParty()) {
            throw new IllegalArgumentException("Only a wait outside names who it waits on; --on goes with --kind outside.");
        }
        return holdTask.hold(reference, kind, request.why(), request.holdUntil(), caller.actor());
    }

    @PostMapping("/release")
    Confirmation release(@PathVariable String reference, Caller caller) {
        caller.requirePrimary("edi release");
        return new Confirmation.Released(releaseTask.release(TaskReference.parse(reference), caller.actor()));
    }
}
