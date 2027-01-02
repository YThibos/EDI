package io.github.ythibos.edi.web.primary;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.primary.PrimarySessions;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class PrimarySessionController {

    private final PrimarySessions sessions;

    PrimarySessionController(PrimarySessions sessions) {
        this.sessions = sessions;
    }

    @GetMapping(value = "/api/primary/sessions/{session}/process", produces = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<String> processHolding(@PathVariable UUID session, Caller caller) {
        caller.requireTheHomeToken("edi up --resume");
        return sessions.processHolding(session)
                .map(process -> ResponseEntity.ok(process.pid() + "\n"))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
