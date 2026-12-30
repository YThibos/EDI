package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class FixedAnswer {

    private static final String NOT_IN_A_KEY = "(?<![-#\\w])";
    private static final String CODE = NOT_IN_A_KEY + "`?(?:400|401|403|404|409|410|422|500|502|503)\\b`?";
    private static final String CODE_SELDOM_A_COUNT = NOT_IN_A_KEY + "(?:401|403|404|409|410|422|502|503)\\b";
    private static final String CODE_IN_A_SPAN = "`(?:400|401|403|404|409|410|422|500|502|503)`";
    private static final String ARTICLE = "(?:(?:an?|the|its)\\s+)";
    private static final String ANSWERING = "\\b(?:answer|respond|repl|refus|reject|fail|return|end)\\w*";
    private static final String GETTING = "\\b(?:see|gets?|gives?|shows?)\\s+";
    private static final String ENDS_THERE = "(?=\\s*(?:[.,;:)]|$)|\\s+(?:for|when|if|without|once|twice|again|instead|after|before|while)\\b)";
    private static final String ENDS_OR_JOINS = "(?:" + ENDS_THERE + "|(?=\\s+(?:back|on|from)\\b|\\s+(?:and|or|to)\\s+(?!more|fewer|less|over|up|\\d)))";

    private static final String CODE_WITH_ITS_PHRASE = CODE + "\\s+(?:not\\s+found|conflict|bad\\s+request|unauthori[sz]ed|forbidden|gone|unprocessable"
            + "|internal\\s+server\\s+error|bad\\s+gateway|service\\s+unavailable)\\b(?!`?\\s+(?:page|screen)\\b)";
    private static final String CODE_CALLED_AN_ANSWER = CODE + "\\s+(?:answers?|status|responses?|errors?)\\b";
    private static final String ANSWERS_THE_CODE = ANSWERING + "\\s+" + ARTICLE + "?" + CODE + ENDS_OR_JOINS;
    private static final String REFUSED_WITH_THE_CODE = ANSWERING + "\\b[^.;:\\n]{0,60}\\bwith\\s+" + ARTICLE + "?" + CODE + ENDS_OR_JOINS;
    private static final String THE_STATUS_IS_THE_CODE = "\\b(?:status|error)\\s+(?:(?:code|is|of)\\s+){0,2}" + CODE + ENDS_OR_JOINS;
    private static final String HTTP_CODE = "\\bhttp\\s+" + CODE;
    private static final String A_CODE = "\\ban?\\s+" + CODE + ENDS_OR_JOINS;
    private static final String SEE_THE_CODE = GETTING + "(?:the|its)\\s+" + CODE + ENDS_THERE;
    private static final String SEE_THE_CODE_IN_A_SPAN = "(?:" + GETTING + "|\\b(?:with|is)\\s+)" + ARTICLE + "?" + CODE_IN_A_SPAN + ENDS_OR_JOINS;
    private static final String SEE_THE_BARE_CODE = GETTING + CODE_SELDOM_A_COUNT + ENDS_THERE;
    private static final String SAME_BYTES = "\\bbyte for byte\\b";
    private static final String TEST_RUN = "\\btest suite\\b|\\b(?:npm|mvnw?|gradlew?)\\s+(?:run\\s+)?(?:test|verify)\\b";
    private static final String MIGRATION_RAN = "\\bmigration\\b.*\\b(?:ran|listed|successful)\\b";

    private static final Pattern WORDINGS = Pattern.compile(String.join("|", CODE_WITH_ITS_PHRASE, CODE_CALLED_AN_ANSWER, ANSWERS_THE_CODE, REFUSED_WITH_THE_CODE, THE_STATUS_IS_THE_CODE,
            HTTP_CODE, A_CODE, SEE_THE_CODE, SEE_THE_CODE_IN_A_SPAN, SEE_THE_BARE_CODE, SAME_BYTES, TEST_RUN, MIGRATION_RAN),
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);

    private FixedAnswer() {
    }

    static boolean isAskedIn(String asked) {
        return WORDINGS.matcher(asked).find();
    }
}
