package io.github.ythibos.edi.domain.speech;

public record LongestSpoken(int characters) {

    public static final LongestSpoken BY_DEFAULT = new LongestSpoken(600);

    public LongestSpoken {
        if (characters < 1) {
            throw new IllegalArgumentException("Speech says 1 character of a reply or more, not " + characters + ".");
        }
    }

    boolean admits(String words) {
        return words.length() <= characters;
    }
}
