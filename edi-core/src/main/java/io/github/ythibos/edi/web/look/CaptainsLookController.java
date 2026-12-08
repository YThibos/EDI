package io.github.ythibos.edi.web.look;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.look.RecordTheCaptainsLook;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class CaptainsLookController {

    private static final String REQUEST = "The captain's look at the console page";

    private final RecordTheCaptainsLook captainsLook;

    CaptainsLookController(RecordTheCaptainsLook captainsLook) {
        this.captainsLook = captainsLook;
    }

    @PostMapping("/api/captains-look")
    Confirmation.Looked look(Caller caller) {
        caller.requireTheCaptain(REQUEST);
        return new Confirmation.Looked(captainsLook.ofTheConsolePageInView());
    }
}
