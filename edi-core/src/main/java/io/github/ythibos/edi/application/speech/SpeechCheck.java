package io.github.ythibos.edi.application.speech;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.speech.PulseAudioClient;
import io.github.ythibos.edi.adapter.speech.SpeechFiles;
import io.github.ythibos.edi.domain.speech.SpeechDevice;
import io.github.ythibos.edi.domain.speech.SpeechPart;

@Service
public class SpeechCheck {

    private final MachineProfile machine;
    private final SpeechFiles files;
    private final PulseAudioClient pulseAudio;

    public SpeechCheck(MachineProfile machine, SpeechFiles files, PulseAudioClient pulseAudio) {
        this.machine = machine;
        this.files = files;
        this.pulseAudio = pulseAudio;
    }

    public SpeechReadiness readiness() {
        SpeechDevice device = machine.speechDevice();
        return new SpeechReadiness(files.directory(), device, SpeechPart.neededOn(device).stream().map(files::stateOf).toList(), pulseAudio.isInstalled());
    }
}
