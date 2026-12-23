package io.github.ythibos.edi.web.console;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.fleet.FleetViewQuery;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class FleetConsoleController {

    private final FleetViewQuery fleet;
    private final FleetConsolePresenter presenter;
    private final Clock clock;

    FleetConsoleController(FleetViewQuery fleet, FleetConsolePresenter presenter, Clock clock) {
        this.fleet = fleet;
        this.presenter = presenter;
        this.clock = clock;
    }

    @GetMapping("/api/fleet")
    ConsoleFleet fleet(Caller caller) {
        caller.requireThePrimaryOrTheCaptain("The Fleet view");
        return presenter.present(fleet.view(), clock.zone());
    }
}
