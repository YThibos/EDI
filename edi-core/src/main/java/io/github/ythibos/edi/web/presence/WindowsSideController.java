package io.github.ythibos.edi.web.presence;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.presence.WindowsSideQuery;
import io.github.ythibos.edi.application.presence.WindowsSideReport;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class WindowsSideController {

    private final WindowsSideQuery windowsSide;

    WindowsSideController(WindowsSideQuery windowsSide) {
        this.windowsSide = windowsSide;
    }

    @GetMapping("/api/windows")
    WindowsSideReport windowsSide(Caller caller) {
        caller.requireTheHomeToken("edi health");
        return windowsSide.current();
    }
}
