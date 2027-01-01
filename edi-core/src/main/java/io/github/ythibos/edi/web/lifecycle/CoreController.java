package io.github.ythibos.edi.web.lifecycle;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.CoreExit;
import io.github.ythibos.edi.application.lifecycle.CoreStop;
import io.github.ythibos.edi.application.lifecycle.StopTheCore;
import io.github.ythibos.edi.application.primary.PrepareThePrimary;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.PrimaryLaunchKey;

@RestController
class CoreController {

    private final PrepareThePrimary primary;
    private final PrimaryLaunchKey launchKey;
    private final StopTheCore stopTheCore;
    private final CoreExit exit;

    CoreController(PrepareThePrimary primary, PrimaryLaunchKey launchKey, StopTheCore stopTheCore, CoreExit exit) {
        this.primary = primary;
        this.launchKey = launchKey;
        this.stopTheCore = stopTheCore;
        this.exit = exit;
    }

    @PostMapping("/api/primary/launch")
    PrimaryLaunchHandOver launchThePrimary(Caller caller) {
        caller.requireTheHomeToken("edi up");
        return new PrimaryLaunchHandOver(primary.prepare(), launchKey.text());
    }

    @PostMapping("/api/core/stop")
    Confirmation stop(@RequestBody StopRequest request, Caller caller) {
        caller.requireThePrimaryOrTheTerminal("edi down");
        Confirmation stopping = stoppingFor(request.stop(), caller);
        exit.afterTheAnswer();
        return stopping;
    }

    private Confirmation stoppingFor(CoreStop stop, Caller caller) {
        return stop == CoreStop.RESTART
                ? new Confirmation.CoreRestarting(stopTheCore.restart())
                : new Confirmation.CoreStopping(stopTheCore.stopFor(stop, caller.callingSession(), caller.actor()));
    }
}
