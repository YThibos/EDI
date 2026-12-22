package io.github.ythibos.edi.cli;

import java.util.regex.Pattern;

final class FileWritingTool {

    private static final Pattern WRITING_TOOL = Pattern.compile("\"tool_name\"\\s*:\\s*\"(?:Write|Edit|MultiEdit|NotebookEdit)\"");

    private FileWritingTool() {
    }

    static boolean isIn(String hookPayload) {
        return WRITING_TOOL.matcher(hookPayload).find();
    }
}
