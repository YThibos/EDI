package io.github.ythibos.edi.domain.delivery;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class HeadingAnchors {

    private static final Pattern OUTSIDE_AN_ANCHOR = Pattern.compile("[^\\p{L}\\p{N} _-]");

    private final Map<String, Integer> timesSeen = new HashMap<>();

    public String anchorOfTheNext(String heading) {
        String anchor = anchorOf(heading);
        int seen = timesSeen.merge(anchor, 1, Integer::sum);
        return seen == 1 ? anchor : anchor + "-" + (seen - 1);
    }

    private static String anchorOf(String heading) {
        return OUTSIDE_AN_ANCHOR.matcher(heading.strip().toLowerCase(Locale.ROOT)).replaceAll("").replace(' ', '-');
    }
}
