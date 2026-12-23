package io.github.ythibos.edi.web.speech;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.speech.SpeechCheck;
import io.github.ythibos.edi.application.speech.SpeechReadiness;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class SpeechController {

    private final SpeechCheck speech;

    SpeechController(SpeechCheck speech) {
        this.speech = speech;
    }

    @GetMapping("/api/speech/check")
    ResponseEntity<SpeechReadiness> check(Caller caller) {
        caller.requireTheHomeToken("edi speech check");
        SpeechReadiness readiness = speech.readiness();
        return ResponseEntity.status(readiness.isReady() ? HttpStatus.OK : HttpStatus.CONFLICT).body(readiness);
    }
}
