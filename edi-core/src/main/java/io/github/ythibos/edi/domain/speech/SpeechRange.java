package io.github.ythibos.edi.domain.speech;

import java.math.BigDecimal;

public record SpeechRange(String setting, double lowest, double highest) {

    public double within(double value) {
        if (!(value >= lowest && value <= highest)) {
            throw new IllegalArgumentException(words() + ", not " + shown(value) + ".");
        }
        return value;
    }

    double parsed(String written) {
        try {
            return within(Double.parseDouble(written.strip()));
        } catch (NumberFormatException unreadable) {
            throw new IllegalArgumentException(words() + ", not \"" + written + "\".", unreadable);
        }
    }

    int parsedWhole(String written) {
        try {
            return (int) within(Integer.parseInt(written.strip()));
        } catch (NumberFormatException unreadable) {
            throw new IllegalArgumentException(words() + " in whole characters, not \"" + written + "\".", unreadable);
        }
    }

    private String words() {
        return "Speech's " + setting + " runs from " + shown(lowest) + " to " + shown(highest);
    }

    private static String shown(double value) {
        return Double.isFinite(value) ? BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() : String.valueOf(value);
    }
}
