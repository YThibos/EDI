package io.github.ythibos.edi.speech;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public final class SpeechProgram {

    private static final int USAGE_ERROR = 2;

    private SpeechProgram() {
    }

    public static void main(String[] arguments) {
        ProgramSettings settings = settingsFrom(arguments);
        SpeechLibraries libraries = settings.speechLibraries();
        libraries.serveOnnxRuntime();
        try (SpeechEngine engine = SettledSpeech.load(settings.speechFiles(), libraries, settings.device(), settings.threads());
             Speaker speaker = new Speaker(engine, settings.player().player(), settings.staleAfter(), SpeechProgram::log);
             SpeechSocket socket = SpeechSocket.openAt(settings.socket())) {
            endWhenTheCoreLetsGo(socket);
            stopSpeakingOnTermination(speaker, socket);
            System.out.println("speaking on " + settings.device().name().toLowerCase(Locale.ROOT) + " with " + settings.threads()
                    + " threads, listening on " + settings.socket());
            socket.serve(speaker);
        }
    }

    private static void log(RecitalEnd end) {
        System.out.println(end.logLine());
    }

    private static ProgramSettings settingsFrom(String[] arguments) {
        try {
            return ProgramSettings.parsed(arguments);
        } catch (IllegalArgumentException wrong) {
            System.err.println(wrong.getMessage());
            System.exit(USAGE_ERROR);
            throw wrong;
        }
    }

    private static void endWhenTheCoreLetsGo(SpeechSocket socket) {
        Thread.ofVirtual().name("core-watch").start(() -> {
            readToTheEnd(System.in);
            socket.close();
        });
    }

    private static void readToTheEnd(InputStream input) {
        try {
            input.transferTo(OutputStream.nullOutputStream());
        } catch (IOException closed) {
            System.err.println("the core's input closed: " + closed.getMessage());
        }
    }

    private static void stopSpeakingOnTermination(Speaker speaker, SpeechSocket socket) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            speaker.close();
            socket.close();
        }, "speech-termination"));
    }
}
