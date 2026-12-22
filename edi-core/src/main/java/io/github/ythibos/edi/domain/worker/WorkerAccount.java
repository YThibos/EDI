package io.github.ythibos.edi.domain.worker;

import io.github.ythibos.edi.domain.AsciiCharacters;

public record WorkerAccount(String user, String group) {

    public static final String DEFAULT_GROUP = "edi-work";

    private static final int LONGEST_NAME = 32;
    private static final char UNDERSCORE = '_';
    private static final char SEPARATOR = '-';

    public WorkerAccount {
        requireAccountName("user", user);
        requireAccountName("group", group);
    }

    public static WorkerAccount named(String user, String group) {
        return new WorkerAccount(user, group == null ? DEFAULT_GROUP : group);
    }

    private static void requireAccountName(String what, String name) {
        if (!isAccountName(name)) {
            throw new IllegalArgumentException("The worker " + what + " \"" + name + "\" is not an account name: it starts with a lower-case letter or an underscore"
                    + " and holds only lower-case letters, digits, underscores and dashes, at most " + LONGEST_NAME + " of them.");
        }
    }

    private static boolean isAccountName(String name) {
        return name != null
                && !name.isEmpty()
                && name.length() <= LONGEST_NAME
                && startsAnAccountName(name.charAt(0))
                && name.chars().allMatch(character -> AsciiCharacters.isLowerCaseLetterOrDigit(character) || character == UNDERSCORE || character == SEPARATOR);
    }

    private static boolean startsAnAccountName(char character) {
        return character == UNDERSCORE || AsciiCharacters.isLowerCaseLetterOrDigit(character) && !AsciiCharacters.isDigit(character);
    }
}
