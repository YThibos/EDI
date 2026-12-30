package io.github.ythibos.edi.web.console;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.fleet.CheckedForTheCaptainQuery;
import io.github.ythibos.edi.application.fleet.TaskLinksQuery;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.console.ConsoleSitrep.CheckedStep;

@RestController
class CheckedForYouController {

    private final CheckedForTheCaptainQuery checked;
    private final SitrepConsolePresenter presenter;
    private final TaskLinksQuery links;

    CheckedForYouController(CheckedForTheCaptainQuery checked, SitrepConsolePresenter presenter, TaskLinksQuery links) {
        this.checked = checked;
        this.presenter = presenter;
        this.links = links;
    }

    @GetMapping("/api/checked-for-you")
    List<CheckedStep> checkedForYou(Caller caller) {
        caller.requireThePrimaryOrTheCaptain("What was checked for the captain");
        return presenter.checkedForYou(checked.latestFirst(), links::linksOf);
    }
}
