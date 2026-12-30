package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class UpdateAsked {

    private static final String THE_COMMAND = "[`'\"]*(?:[^`\\n]{0,40}(?:&&|;)\\s*)?(?:sudo\\s+)?(?:\\./)?(?:edi\\s+(?:update|up)\\b(?!\\s+and\\s+running)|ops/install\\.sh\\b)";
    private static final String RUNNING = "\\b(?:run|rerun|start|enter|type|execute|use|launch|call|do)\\b";
    private static final String BRINGING_UP_TO_DATE = "\\b(?:update|upgrade|reinstall|install|restart|bring|run|start)\\b";
    private static final String NOTHING_TOLD_YET = AskedWords.SENTENCE_START + AskedWords.wordsWithout(AskedWords.TELLING + "|how|asks?");

    private static final String RUN_THE_COMMAND = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + RUNNING + "\\s+(?:(?:the|an?|command|both|again)\\s+){0,2}" + THE_COMMAND;
    private static final String WITH_THE_COMMAND = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + "\\b(?:with|via|through)\\s+" + THE_COMMAND;
    private static final String THE_COMMAND_AFTER_ANOTHER = AskedWords.SENTENCE_START + AskedWords.PLAIN_WORDS + RUNNING + AskedWords.PLAIN_WORDS + "\\b(?:and|then)\\s+"
            + THE_COMMAND;
    private static final String THEN_THE_COMMAND = "[.;,]\\s+(?:and\\s+)?then\\s+" + THE_COMMAND;
    private static final String THE_COMMAND_BEHIND_A_COLON = AskedWords.SENTENCE_START + AskedWords.PLAIN_WORDS + BRINGING_UP_TO_DATE + AskedWords.PLAIN_WORDS + ":\\s+"
            + THE_COMMAND;
    private static final String SEE_THAT_THE_COMMAND_RUNS = "\\b(?:let|make\\s+sure(?:\\s+that)?|ensure(?:\\s+that)?|see\\s+to\\s+it\\s+that)\\s+" + THE_COMMAND;
    private static final String THE_COMMAND_ALONE = "^(?:(?:after|once|when)\\b[^,\\n]*,\\s+)?" + THE_COMMAND;
    private static final String PRESUPPOSED = NOTHING_TOLD_YET + "\\b(?:after|(?:once|after|when)\\s+(?:you\\s+(?:have\\s+)?)?(?:run|ran|running))\\s+(?:an?\\s+|the\\s+)?" + THE_COMMAND;
    private static final String UPDATE_EDI = AskedWords.ACT_START + AskedWords.PLAIN_WORDS
            + "\\b(?:update|upgrade|reinstall)\\s+(?:the\\s+)?(?:installed\\s+(?:build|core|edi)\\b|edi\\b(?!['\u2019]))";

    static final Pattern WORDINGS = AskedWords.anyOf(RUN_THE_COMMAND, WITH_THE_COMMAND, THE_COMMAND_AFTER_ANOTHER, THEN_THE_COMMAND, THE_COMMAND_BEHIND_A_COLON,
            SEE_THAT_THE_COMMAND_RUNS, THE_COMMAND_ALONE, PRESUPPOSED, UPDATE_EDI);

    private UpdateAsked() {
    }
}
