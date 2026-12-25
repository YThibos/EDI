package io.github.ythibos.edi.domain.speech;

import java.util.List;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.reply.Reply;

public record SpokenReply(String words) {

    private static final String REST_ON_SCREEN = "The rest is on screen.";
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?][\"'’”)]*(?=\\s|$)");
    private static final Pattern CLAUSE_MARKS_AT_THE_END = Pattern.compile("[\\s,;:]+$");

    public static SpokenReply of(Reply reply, LongestSpoken longest) {
        List<String> sentences = ReplyBlocks.in(reply.text()).stream().map(ReplyBlock::spoken).flatMap(Optional::stream).toList();
        return new SpokenReply(withinLongest(joined(withRepeatedNoticesMerged(sentences)), longest));
    }

    public boolean isSilent() {
        return words.isEmpty();
    }

    private static List<String> withRepeatedNoticesMerged(List<String> sentences) {
        return IntStream.range(0, sentences.size())
                .filter(place -> place == 0 || !repeatsANotice(sentences.get(place), sentences.get(place - 1)))
                .mapToObj(sentences::get)
                .toList();
    }

    private static boolean repeatsANotice(String sentence, String previous) {
        return sentence.equals(previous) && ReplyBlock.namesWhatIsOnScreen(sentence);
    }

    private static String joined(List<String> sentences) {
        return sentences.stream().collect(Collectors.joining(" "));
    }

    private static String withinLongest(String words, LongestSpoken longest) {
        if (longest.admits(words)) {
            return words;
        }
        String heard = upToTheLastSentenceEnd(words, longest).or(() -> upToTheLastWord(words, longest)).orElse("");
        return (heard + " " + REST_ON_SCREEN).strip();
    }

    private static Optional<String> upToTheLastSentenceEnd(String words, LongestSpoken longest) {
        return SENTENCE_END.matcher(words).results()
                .map(MatchResult::end)
                .filter(end -> end <= longest.characters())
                .reduce((earlier, later) -> later)
                .map(end -> words.substring(0, end));
    }

    private static Optional<String> upToTheLastWord(String words, LongestSpoken longest) {
        int lastSpace = words.lastIndexOf(' ', longest.characters() - 1);
        if (lastSpace <= 0) {
            return Optional.empty();
        }
        return Optional.of(CLAUSE_MARKS_AT_THE_END.matcher(words.substring(0, lastSpace)).replaceAll("") + ".");
    }
}
