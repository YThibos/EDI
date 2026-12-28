package io.github.ythibos.edi.speech.playback;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.util.List;

import io.github.ythibos.edi.speech.SpeechFailure;

final class WindowsPlayer implements Player {

    private static final List<String> SOUND_PLAYER = List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
            "$wave = New-Object System.IO.MemoryStream; [Console]::OpenStandardInput().CopyTo($wave); $wave.Position = 0; "
                    + "(New-Object System.Media.SoundPlayer $wave).PlaySync()");

    @Override
    public Playback start(int sampleRate) {
        return new SoundPlayerPlayback(sampleRate);
    }

    private static final class SoundPlayerPlayback implements Playback {

        private final int sampleRate;
        private Process playing;
        private boolean stopped;

        SoundPlayerPlayback(int sampleRate) {
            this.sampleRate = sampleRate;
        }

        @Override
        public void play(double[] samples) {
            try {
                Process player = started();
                hear(player, WaveFile.of(samples, sampleRate));
                awaitTheEndOf(player);
            } catch (IOException refused) {
                throw new SpeechFailure("the Windows sound player cannot play: " + refused.getMessage(), refused);
            }
        }

        @Override
        public void finish() {
        }

        @Override
        public synchronized void stop() {
            stopped = true;
            if (playing != null) {
                playing.destroyForcibly();
            }
        }

        @SuppressWarnings("java:S4036") // powershell.exe is found on the path Windows gives the program, as speech.md records
        private synchronized Process started() throws IOException {
            if (stopped) {
                throw new SpeechFailure("the Windows sound player was stopped");
            }
            playing = new ProcessBuilder(SOUND_PLAYER).redirectOutput(Redirect.DISCARD).redirectError(Redirect.INHERIT).start();
            return playing;
        }

        private static void hear(Process player, byte[] wave) throws IOException {
            try (OutputStream input = player.getOutputStream()) {
                input.write(wave);
            }
        }

        private void awaitTheEndOf(Process player) {
            try {
                int exitCode = player.waitFor();
                if (exitCode != 0 && !isStopped()) {
                    throw new SpeechFailure("the Windows sound player ended with exit code " + exitCode);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }

        private synchronized boolean isStopped() {
            return stopped;
        }
    }
}
