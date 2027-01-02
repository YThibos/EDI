package io.github.ythibos.edi.web.delivery;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.delivery.ReadTheForge;
import io.github.ythibos.edi.domain.delivery.FailedChecks;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.MergeRequestReading;
import io.github.ythibos.edi.web.access.Caller;

@RestController
@RequestMapping("/api/forge")
class ForgeController {

    private final ReadTheForge forge;

    ForgeController(ReadTheForge forge) {
        this.forge = forge;
    }

    @GetMapping("/issues/{number}")
    Issue issue(@PathVariable int number, Caller caller) {
        return forge.issueFor(caller.requireWorker("edi forge issue").task(), number);
    }

    @GetMapping("/requests/{number}")
    MergeRequestReading request(@PathVariable int number, Caller caller) {
        return forge.mergeRequestFor(caller.requireWorker("edi forge request").task(), number);
    }

    @GetMapping("/failed-log")
    FailedChecks failedLog(Caller caller) {
        return forge.failedChecksOnTheRequestOf(caller.requireWorker("edi forge failed-log").task());
    }
}
