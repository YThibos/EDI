package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

public sealed interface StepReference {

    Pattern SCHEME = Pattern.compile("^[a-zA-Z][\\w+.-]*:");
    String HEADING_MARK = "#";
    String FILE_SCHEME = "file:";
    String FILE_ADDRESS_ROOT = "///";
    String HOME_PREFIX = "~/";
    String ROOT = "/";
    String HERE = "./";

    static StepReference to(String target) {
        if (target.startsWith(HEADING_MARK)) {
            return new ToAHeading(target.substring(HEADING_MARK.length()));
        }
        if (target.regionMatches(true, 0, FILE_SCHEME, 0, FILE_SCHEME.length())) {
            return new ToAPathOnTheMachine(pathOfAFileAddress(target.substring(FILE_SCHEME.length())));
        }
        if (SCHEME.matcher(target).lookingAt()) {
            return new ToTheWeb(target);
        }
        if (target.startsWith(ROOT) || target.startsWith(HOME_PREFIX)) {
            return new ToAPathOnTheMachine(target);
        }
        return new ToARepositoryFile(target.startsWith(HERE) ? target.substring(HERE.length()) : target);
    }

    private static String pathOfAFileAddress(String afterTheScheme) {
        return afterTheScheme.startsWith(FILE_ADDRESS_ROOT) ? afterTheScheme.substring(FILE_ADDRESS_ROOT.length() - 1) : afterTheScheme;
    }

    record ToAHeading(String anchor) implements StepReference {
    }

    record ToTheWeb(String address) implements StepReference {
    }

    record ToARepositoryFile(String path) implements StepReference {
    }

    record ToAPathOnTheMachine(String path) implements StepReference {

        public boolean startsAtTheHome() {
            return path.startsWith(HOME_PREFIX);
        }

        public String pathFromTheHome() {
            return path.substring(HOME_PREFIX.length());
        }
    }
}
