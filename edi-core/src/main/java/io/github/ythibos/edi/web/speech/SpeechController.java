package io.github.ythibos.edi.web.speech;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.speech.SpeechCheck;
import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.application.speech.SpeechReadiness;
import io.github.ythibos.edi.application.speech.SwitchSpeech;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class SpeechController {

    private static final String SPEECH = "/api/speech";

    private final SpeechCheck speech;
    private final SwitchSpeech switching;

    SpeechController(SpeechCheck speech, SwitchSpeech switching) {
        this.speech = speech;
        this.switching = switching;
    }

    @GetMapping(path = SPEECH, produces = MediaType.TEXT_PLAIN_VALUE)
    SpeechInForce inForce(Caller caller) {
        caller.requireTheHomeToken("edi speech show");
        return switching.inForce();
    }

    @PostMapping(path = SPEECH, produces = MediaType.TEXT_PLAIN_VALUE)
    SpeechInForce switched(@RequestBody SpeechRequest request, Caller caller) {
        caller.requireThePrimaryOrTheTerminal("edi speech on or off");
        return switching.switchTo(request.switchesOn());
    }

    @GetMapping("/api/speech/check")
    ResponseEntity<SpeechReadiness> check(Caller caller) {
        caller.requireTheHomeToken("edi speech check");
        SpeechReadiness readiness = speech.readiness();
        return ResponseEntity.status(readiness.isReady() ? HttpStatus.OK : HttpStatus.CONFLICT).body(readiness);
    }
}
