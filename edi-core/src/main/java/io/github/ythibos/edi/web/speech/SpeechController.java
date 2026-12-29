package io.github.ythibos.edi.web.speech;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.speech.ChangeSpeech;
import io.github.ythibos.edi.application.speech.SpeakTheSample;
import io.github.ythibos.edi.application.speech.SpeechCheck;
import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.application.speech.SpeechReadiness;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class SpeechController {

    private static final String SPEECH = "/api/speech";
    private static final String SAMPLE = "/api/speech/sample";

    private final SpeechCheck speech;
    private final ChangeSpeech change;
    private final SpeakTheSample sample;

    SpeechController(SpeechCheck speech, ChangeSpeech change, SpeakTheSample sample) {
        this.speech = speech;
        this.change = change;
        this.sample = sample;
    }

    @GetMapping(path = SPEECH, produces = MediaType.TEXT_PLAIN_VALUE)
    SpeechInForce inForce(Caller caller) {
        caller.requireThePrimaryOrTheCaptain("edi speech show");
        return change.inForce();
    }

    @GetMapping(path = SPEECH, produces = MediaType.APPLICATION_JSON_VALUE)
    SpeechView settingsView(Caller caller) {
        caller.requireThePrimaryOrTheCaptain("The speech settings");
        return SpeechView.of(change.settings());
    }

    @PostMapping(path = SPEECH, produces = MediaType.TEXT_PLAIN_VALUE)
    SpeechInForce changed(@RequestBody SpeechRequest request, Caller caller) {
        requireAllowed(caller, "edi speech on, off or set");
        return change.change(request.chosenChange());
    }

    @PostMapping(path = SPEECH, produces = MediaType.APPLICATION_JSON_VALUE)
    SpeechView changedView(@RequestBody SpeechRequest request, Caller caller) {
        return SpeechView.of(changed(request, caller).settings());
    }

    @PostMapping(path = SAMPLE, produces = MediaType.TEXT_PLAIN_VALUE)
    SpeechInForce sampled(@RequestBody SpeechRequest request, Caller caller) {
        requireAllowed(caller, "edi speech sample");
        return sample.speakIn(request.draft());
    }

    @PostMapping(path = SAMPLE, produces = MediaType.APPLICATION_JSON_VALUE)
    SpeechView sampledView(@RequestBody SpeechRequest request, Caller caller) {
        return SpeechView.of(sampled(request, caller).settings());
    }

    @GetMapping("/api/speech/check")
    ResponseEntity<SpeechReadiness> check(Caller caller) {
        caller.requireTheHomeToken("edi speech check");
        SpeechReadiness readiness = speech.readiness();
        return ResponseEntity.status(readiness.isReady() ? HttpStatus.OK : HttpStatus.CONFLICT).body(readiness);
    }

    private static void requireAllowed(Caller caller, String command) {
        if (!(caller instanceof Caller.Captain)) {
            caller.requireThePrimaryOrTheTerminal(command);
        }
    }
}
