package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class UpdateAsked {

    private static final String THE_COMMAND = "[`'\"]*(?:[^`\\n]{0,40}(?:&&|;)\\s*)?(?:sudo\\s+)?(?:\\./)?(?:edi\\s+(?:update|up)\\b(?!\\s+and\\s+running)|ops/install\\.sh\\b)";
    private static final String RUNNING = "\\b(?:run|rerun|start|enter|type|execute|use|launch|call|do)\\b";
    private static final String BRINGING_UP_TO_DATE = "\\b(?:update|upgrade|reinstall|install|restart|bring|run|start)\\b";
    private static final String EDI_ITSELF = "(?:the\\s+)?(?:installed\\s+(?:build|core|edi)\\b|edi\\b(?!['\u2019]))";
    private static final String A_LOOK_AT_WHAT_IS_TOLD = "how|prints?|(?<=\\b(?:read|see|judge|check)\\s(?:the|an?)\\s(?:\\w{1,20}\\s)?)(?:notice|message|output|report)";
    private static final String UP_TO_THE_UPDATE = AskedWords.SENTENCE_START + AskedWords.wordsWithout(A_LOOK_AT_WHAT_IS_TOLD);
    private static final String NEEDS_NO_PASSWORD = "[^.;\\n]*\\b(?:(?:without|no)\\s+(?:an?\\s+)?password|sudoers)\\b";

    private static final String RUN_THE_COMMAND = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + RUNNING + "\\s+(?:(?:the|an?|command|both|again)\\s+){0,2}" + THE_COMMAND;
    private static final String WITH_THE_COMMAND = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + "\\b(?:with|via|through)\\s+" + THE_COMMAND;
    private static final String THE_COMMAND_AFTER_ANOTHER = AskedWords.SENTENCE_START + AskedWords.PLAIN_WORDS + RUNNING + AskedWords.PLAIN_WORDS + "\\b(?:and|then)\\s+"
            + THE_COMMAND;
    private static final String THEN_THE_COMMAND = "[.;,]\\s+(?:and\\s+)?then\\s+" + THE_COMMAND;
    private static final String THE_COMMAND_BEHIND_A_COLON = AskedWords.ACT_START + BRINGING_UP_TO_DATE + AskedWords.PLAIN_WORDS + ":\\s+" + THE_COMMAND;
    private static final String SEE_THAT_THE_COMMAND_RUNS = "\\b(?:let|make\\s+sure(?:\\s+that)?|ensure(?:\\s+that)?|see\\s+to\\s+it\\s+that)\\s+(?!" + NEEDS_NO_PASSWORD + ")"
            + THE_COMMAND;
    private static final String THE_COMMAND_ALONE = "^(?:(?:after|once|when)\\b[^,\\n]*,\\s+)?" + THE_COMMAND;
    private static final String ONCE_THE_COMMAND_RAN = UP_TO_THE_UPDATE + "\\b(?:after|(?:once|after|when)\\s+(?:you\\s+(?:have\\s+)?)?(?:run|ran|running))\\s+(?:an?\\s+|the\\s+)?"
            + THE_COMMAND;
    private static final String ONCE_EDI_IS_UPDATED = UP_TO_THE_UPDATE + "\\b(?:after|once|when)\\s+(?:you\\s+(?:have\\s+)?)?"
            + "(?:(?:updat|upgrad|reinstall)(?:e|ed|ing)?|(?:an?|the)\\s+update\\s+of)\\s+" + EDI_ITSELF;
    private static final String UPDATE_EDI = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + "\\b(?:update|upgrade|reinstall)\\s+" + EDI_ITSELF;

    static final Pattern WORDINGS = AskedWords.anyOf(RUN_THE_COMMAND, WITH_THE_COMMAND, THE_COMMAND_AFTER_ANOTHER, THEN_THE_COMMAND, THE_COMMAND_BEHIND_A_COLON,
            SEE_THAT_THE_COMMAND_RUNS, THE_COMMAND_ALONE, ONCE_THE_COMMAND_RAN, ONCE_EDI_IS_UPDATED,
            UPDATE_EDI);

    private UpdateAsked() {
    }
}
