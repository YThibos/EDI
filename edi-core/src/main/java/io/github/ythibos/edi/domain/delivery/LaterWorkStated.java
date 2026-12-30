package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class LaterWorkStated {

    private static final String A_LATER_SLICE = "\\b(?:later|next|following)\\s+slices?\\b";
    private static final String A_PIECE_OF_WORK = "\\b(?:work|tasks?|slices?|S\\d+|[A-Z]{2,}-\\d+)\\b";
    private static final String BY_A_CLICK = "\\s+(?:with|by|from)\\s+(?:one|an?|its|hand)\\b";

    private static final String WORK_MAY_START = AskedWords.SENTENCE_START + AskedWords.PLAIN_WORDS + A_PIECE_OF_WORK + AskedWords.PLAIN_WORDS
            + "\\b(?:may|can)\\s+(?:now\\s+)?(?:start|begin)\\b(?!" + BY_A_CLICK + ")";
    private static final String A_LATER_SLICE_WILL = AskedWords.SENTENCE_START + AskedWords.PLAIN_WORDS + "(?:" + A_LATER_SLICE + "|\\bS\\d+)"
            + "\\s+(?:will|shall|may|can|must|needs?|builds?|adds?|brings?|starts?|comes?)\\b";
    private static final String LEAVE_IT_FOR_A_LATER_SLICE = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + "\\b(?:leave|plan|build|start|begin)\\b"
            + AskedWords.PLAIN_WORDS + A_LATER_SLICE;
    private static final String IT_COMES_IN_A_LATER_SLICE = AskedWords.SENTENCE_START + "(?:which\\s+)?" + AskedWords.PLAIN_WORDS
            + "\\b(?:comes?|follows?|waits?|left|built|planned)\\s+(?:in|for|to|with|by|until)\\s+(?:a|the)\\s+" + A_LATER_SLICE;

    static final Pattern WORDINGS = AskedWords.anyOf(WORK_MAY_START, A_LATER_SLICE_WILL, LEAVE_IT_FOR_A_LATER_SLICE, IT_COMES_IN_A_LATER_SLICE);

    private LaterWorkStated() {
    }
}
