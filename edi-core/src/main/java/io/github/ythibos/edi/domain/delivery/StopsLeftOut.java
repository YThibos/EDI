package io.github.ythibos.edi.domain.delivery;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record StopsLeftOut(Map<String, String> reasons) {

    public static final String HEADING = "Stops left out";
    public static final String FORM = "- `step:<task>:<number>`: <why>";
    public static final StopsLeftOut NONE = new StopsLeftOut(Map.of());

    private static final Pattern STOP_WITH_ITS_REASON = Pattern.compile(
            "^\\s{0,3}[-*+]\\s++`?+(?<stop>step:[a-z0-9-]++:\\d++)`?+\\s*+:\\s*+(?<reason>[^\\p{L}\\p{N}]*+[\\p{L}\\p{N}].*)$");

    public StopsLeftOut {
        reasons = Map.copyOf(reasons);
    }

    static StopsLeftOut in(List<String> sectionBody) {
        Map<String, String> reasons = new HashMap<>();
        sectionBody.stream().map(STOP_WITH_ITS_REASON::matcher).filter(Matcher::matches)
                .forEach(line -> reasons.put(line.group("stop"), line.group("reason").strip()));
        return new StopsLeftOut(reasons);
    }

    public Optional<String> reasonFor(StepAfterLanding stop) {
        return Optional.ofNullable(reasons.get(stop.call().toString()));
    }
}
