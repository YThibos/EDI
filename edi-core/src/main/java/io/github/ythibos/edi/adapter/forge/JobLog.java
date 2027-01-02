package io.github.ythibos.edi.adapter.forge;

import java.util.function.Supplier;
import java.util.regex.Pattern;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.domain.delivery.CheckOnTheHead;
import io.github.ythibos.edi.domain.delivery.FailedCheckLog;

final class JobLog {

    private static final Pattern TERMINAL_CODES = Pattern.compile("section_(?:start|end):\\d+:[^\\r\\n]*\\r|\\u001B\\[[0-9;?]*[A-Za-z]|\\r(?=\\n)");

    private JobLog() {
    }

    static FailedCheckLog of(CheckOnTheHead check, Supplier<String> reading) {
        try {
            return FailedCheckLog.of(check, readable(reading.get()));
        } catch (ProgramFailure refused) {
            return FailedCheckLog.notGiven(check, refused.getMessage());
        }
    }

    private static String readable(String log) {
        return TERMINAL_CODES.matcher(log).replaceAll("").strip();
    }
}
