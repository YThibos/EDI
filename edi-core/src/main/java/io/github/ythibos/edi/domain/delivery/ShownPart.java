package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class ShownPart {

    private static final String CLAUSE = "(?:^|[.;:]\\s+|,\\s+(?:(?:and|then)\\s+)?|\\b(?:and|then)\\s+)";
    private static final String LOOKING = "(?:see(?!\\s+to\\s+it)|look|read|open|check|watch|press|click|tap|choose|compare|scroll|zoom|hover|hold|find|visit)\\b";
    private static final String ACTING = "(?:run|rerun|start|begin|push|sync|synchronise|update|upgrade|reinstall|install|type|call|use|ask|tell|let|leave|plan|build)\\b";
    private static final String PUT_OFF = ",\\s+which\\s+(?:comes?|follows?|waits?|is\\s+(?:left|built|planned))\\b";
    private static final Pattern FROM_A_LOOK_TO_THE_NEXT_ACT = Pattern.compile(
            "(" + CLAUSE + ")" + LOOKING + ".*?(?=" + PUT_OFF + "|(?:,\\s+(?:(?:and|then)\\s+)?|\\b(?:and|then)\\s+)" + ACTING + "|[.;](?:\\s|$)|$)",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);

    private ShownPart() {
    }

    static String removedFrom(String text) {
        return FROM_A_LOOK_TO_THE_NEXT_ACT.matcher(text).replaceAll("$1");
    }
}
