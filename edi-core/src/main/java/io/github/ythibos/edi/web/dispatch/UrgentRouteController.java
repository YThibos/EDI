package io.github.ythibos.edi.web.dispatch;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.dispatch.UrgentRouteQuery;
import io.github.ythibos.edi.application.dispatch.UrgentRouteReport;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class UrgentRouteController {

    private final UrgentRouteQuery urgentRoute;

    UrgentRouteController(UrgentRouteQuery urgentRoute) {
        this.urgentRoute = urgentRoute;
    }

    @GetMapping("/api/dispatch-rules/urgent-route")
    UrgentRouteReport urgentRoute(Caller caller) {
        caller.requireTheHomeToken("edi health");
        return urgentRoute.current();
    }
}
