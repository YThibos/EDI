package io.github.ythibos.edi.domain.guard;

import java.util.List;

final class ReviewReports {

    static final String PROGRAM = "edi";

    private static final List<String> REPORT = List.of("review", "report");

    private ReviewReports() {
    }

    static boolean areSentBy(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.size() >= REPORT.size() && arguments.subList(0, REPORT.size()).equals(REPORT);
    }
}
