package io.github.ythibos.edi.speech.playback;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.util.List;

import io.github.ythibos.edi.speech.SpeechFailure;

final class PulseAudioPlayer implements Player {

    private static final String CLIENT = "pacat";
    private static final int LATENCY_MILLISECONDS = 50;

    @Override
    public Playback start(int sampleRate) {
        try {
            return new ClientPlayback(new ProcessBuilder(clientFor(sampleRate)).redirectOutput(Redirect.DISCARD).redirectError(Redirect.INHERIT).start());
        } catch (IOException unstartable) {
            throw new SpeechFailure("the PulseAudio client " + CLIENT + " cannot start: " + unstartable.getMessage(), unstartable);
        }
    }

    private static List<String> clientFor(int sampleRate) {
        return List.of(CLIENT, "--playback", "--raw", "--format=s16le", "--channels=1", "--rate=" + sampleRate,
                "--latency-msec=" + LATENCY_MILLISECONDS, "--client-name=edi-speech", "--stream-name=speech");
    }

    private static final class ClientPlayback implements Playback {

        private final Process client;
        private final OutputStream audio;

        ClientPlayback(Process client) {
            this.client = client;
            this.audio = client.getOutputStream();
        }

        @Override
        public void play(double[] samples) {
            try {
                audio.write(Pcm16.littleEndian(samples));
                audio.flush();
            } catch (IOException refused) {
                throw new SpeechFailure("the PulseAudio client stopped taking audio: " + refused.getMessage(), refused);
            }
        }

        @Override
        public void finish() {
            try {
                audio.close();
                requireASuccessfulEnd(client.waitFor());
            } catch (IOException refused) {
                throw new SpeechFailure("the PulseAudio client stopped taking audio: " + refused.getMessage(), refused);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }

        @Override
        public void stop() {
            client.destroyForcibly();
        }

        private static void requireASuccessfulEnd(int exitCode) {
            if (exitCode != 0) {
                throw new SpeechFailure("the PulseAudio client ended with exit code " + exitCode);
            }
        }
    }
}
