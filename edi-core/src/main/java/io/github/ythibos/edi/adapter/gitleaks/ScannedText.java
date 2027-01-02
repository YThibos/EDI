package io.github.ythibos.edi.adapter.gitleaks;

import java.nio.charset.StandardCharsets;

record ScannedText(String name, String text) {

    private static final int BYTES_READ_WHOLE = 100_000;
    static final String END_OF_TEXT = "edi-end-of-text";
    private static final String END_MARK = "edi handed gitleaks this text up to here";
    static final String END_OF_TEXT_RULE = """
            [[rules]]
            id = "%s"
            regex = '''%s'''
            """.formatted(END_OF_TEXT, END_MARK);
    private static final int BYTES_AROUND_THE_TEXT = 1_000;
    static final int LONGEST = BYTES_READ_WHOLE - BYTES_AROUND_THE_TEXT;
    private static final String CLOSING = "\n# " + END_MARK + "\n";
    static final String OPENING = "#".repeat(BYTES_AROUND_THE_TEXT - CLOSING.length() - 1) + "\n";
    private static final int LINES_OF_THE_OPENING = 1;

    boolean isTooLongToReadWhole() {
        return text.getBytes(StandardCharsets.UTF_8).length > LONGEST;
    }

    String asHandedToGitleaks() {
        return OPENING + text + CLOSING;
    }

    static int lineInTheText(int lineInTheFile) {
        return lineInTheFile - LINES_OF_THE_OPENING;
    }
}
