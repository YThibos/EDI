package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class FixedAnswer {

    private static final String CODE = "(?<![-#\\w])`?(?:400|401|403|404|409|410|422|500|502|503)\\b`?";
    private static final String CODE_THAT_IS_SELDOM_A_COUNT = "(?<![-#\\w])(?:401|403|404|409|410|422|502|503)\\b";
    private static final String CODE_IN_A_SPAN = "`(?:400|401|403|404|409|410|422|500|502|503)`";
    private static final String REASON_PHRASE = "\\s+(?:not\\s+found|conflict|bad\\s+request|unauthori[sz]ed|forbidden|gone|unprocessable|internal\\s+server\\s+error"
            + "|bad\\s+gateway|service\\s+unavailable)\\b(?!`?\\s+(?:page|screen)\\b)";
    private static final String ENDS_THE_ANSWER = "(?=\\s*(?:[.,;:)]|$)|\\s+(?:for|when|if|without|once|twice|again|instead|after|before|while)\\b)";
    private static final String ENDS_OR_JOINS = "(?=\\s*(?:[.,;:)]|$)|\\s+(?:for|when|if|without|once|twice|again|instead|after|before|while|on|from)\\b"
            + "|\\s+(?:and|or|to)\\s+(?!more|fewer|less|over|up|\\d))";
    private static final String ANSWERING = "\\b(?:answer|respond|repl|refus|reject|fail|return|end)\\w*";
    private static final Pattern WORDS = Pattern.compile(
            CODE + REASON_PHRASE
                    + "|" + CODE + "\\s+(?:answers?|status|responses?|errors?)\\b"
                    + "|" + ANSWERING + "\\s+(?:(?:an?|the)\\s+)?" + CODE + ENDS_OR_JOINS
                    + "|" + ANSWERING + "\\b[^.;:\\n]{0,60}\\bwith\\s+(?:(?:an?|the)\\s+)?" + CODE + ENDS_OR_JOINS
                    + "|\\b(?:status|error)\\s+(?:(?:code|is|of)\\s+){0,2}" + CODE + ENDS_OR_JOINS
                    + "|\\bhttp\\s+" + CODE
                    + "|\\ban?\\s+" + CODE + "(?:\\s+back\\b|" + ENDS_OR_JOINS + ")"
                    + "|\\b(?:see|gets?|gives?|with|shows?|is)\\s+" + CODE_IN_A_SPAN + ENDS_OR_JOINS
                    + "|\\b(?:see|gets?|gives?|shows?)\\s+" + CODE_THAT_IS_SELDOM_A_COUNT + ENDS_THE_ANSWER
                    + "|\\bbyte for byte\\b|\\btest suite\\b|\\b(?:npm|mvnw?|gradlew?)\\s+(?:run\\s+)?(?:test|verify)\\b"
                    + "|\\bmigration\\b.*\\b(?:ran|listed|successful)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);

    private FixedAnswer() {
    }

    static boolean isAskedIn(String asked) {
        return WORDS.matcher(asked).find();
    }
}
