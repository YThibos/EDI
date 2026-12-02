package io.github.ythibos.edi.domain.status;

public final class WorkerWords {

    private static final String LABEL = "the worker's words: ";

    private WorkerWords() {
    }

    public static String quoted(String text) {
        return LABEL + "\"" + text.strip() + "\"";
    }

    public static String reported(StatusReport report) {
        return report.isSettledByASteer() ? report.text() : quoted(report.text());
    }
}
