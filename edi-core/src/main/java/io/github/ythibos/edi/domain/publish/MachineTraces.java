package io.github.ythibos.edi.domain.publish;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class MachineTraces {

    private static final Pattern HOME_PATH = Pattern.compile(
            "(?<![\\w.])(?:(?:/home/|/Users/|/mnt/[a-z]/Users/)[\\w.-]+/|/root/|[A-Za-z]:\\\\Users\\\\[\\w.-]+\\\\)");
    private static final Pattern E_MAIL_ADDRESS = Pattern.compile("[\\w.%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");
    private static final Pattern PRIVATE_ADDRESS = Pattern.compile("(?<![\\w.])"
            + "(?:10\\.\\d{1,3}|172\\.(?:1[6-9]|2\\d|3[01])|192\\.168|169\\.254|100\\.(?:6[4-9]|[7-9]\\d|1[01]\\d|12[0-7]))"
            + "\\.\\d{1,3}\\.(\\d{1,3})(?![\\w.])");
    private static final List<String> NO_SINGLE_HOST = List.of("0", "255");

    private MachineTraces() {
    }

    static Stream<TextFinding> findingsIn(String text, String place) {
        return Stream.of(
                        findingIf(HOME_PATH.matcher(text).find(), PublishRule.PERSONAL_PATH, place, "a home path"),
                        findingIf(E_MAIL_ADDRESS.matcher(text).find(), PublishRule.ACCOUNT, place, "an e-mail address"),
                        findingIf(namesAPrivateHost(text), PublishRule.NETWORK_ADDRESS, place, "a private network address"))
                .flatMap(Optional::stream);
    }

    private static Optional<TextFinding> findingIf(boolean found, PublishRule rule, String place, String what) {
        return found ? Optional.of(new TextFinding(rule, place, what)) : Optional.empty();
    }

    private static boolean namesAPrivateHost(String text) {
        Matcher address = PRIVATE_ADDRESS.matcher(text);
        while (address.find()) {
            if (!NO_SINGLE_HOST.contains(address.group(1))) {
                return true;
            }
        }
        return false;
    }
}
