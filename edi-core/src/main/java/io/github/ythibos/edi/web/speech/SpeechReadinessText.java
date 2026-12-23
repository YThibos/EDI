package io.github.ythibos.edi.web.speech;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.speech.PulseAudioClient;
import io.github.ythibos.edi.application.speech.SpeechReadiness;
import io.github.ythibos.edi.domain.speech.SpeechPartState;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class SpeechReadinessText implements TextPresenter<SpeechReadiness> {

    private static final String WHAT_INSTALLS_THE_FILES = "ops/speech/install.sh installs what is not installed, missing or damaged;"
            + " for a machine without the network, ops/speech/bundle.sh gathers a bundle on another and ops/speech/install.sh --bundle installs from it.";
    private static final String WHAT_INSTALLS_THE_CLIENT = "missing; install it yourself with sudo apt install " + PulseAudioClient.PACKAGE;

    @Override
    public Class<SpeechReadiness> presents() {
        return SpeechReadiness.class;
    }

    @Override
    public String text(SpeechReadiness readiness) {
        List<String> lines = new ArrayList<>();
        lines.add("Speech files in " + readiness.files() + ", for device " + readiness.device().profileName() + ":");
        readiness.parts().forEach(part -> lines.add("  " + part.part().description() + ": " + conditionOf(part) + "."));
        lines.add("PulseAudio client " + PulseAudioClient.PLAYER + ": " + (readiness.pulseAudioClientInstalled() ? "installed" : WHAT_INSTALLS_THE_CLIENT) + ".");
        if (!readiness.everyPartIsReady()) {
            lines.add(WHAT_INSTALLS_THE_FILES);
        }
        lines.add(readiness.isReady() ? "Speech has everything it needs." : "Speech is not ready yet.");
        return String.join("\n", lines) + "\n";
    }

    private static String conditionOf(SpeechPartState part) {
        if (!part.installed()) {
            return "not installed";
        }
        if (part.isReady()) {
            return "ready";
        }
        return String.join("; ", Stream.of(listed("damaged", part.damagedFiles()), listed("missing", part.missingFiles())).filter(found -> !found.isEmpty()).toList());
    }

    private static String listed(String condition, List<String> files) {
        return files.isEmpty() ? "" : condition + " " + String.join(", ", files);
    }
}
