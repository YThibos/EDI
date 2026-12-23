package io.github.ythibos.edi.domain.validation;

public final class ProxyCredentials {

    private static final String MASK = "***";
    private static final String SCHEME_END = "://";

    private ProxyCredentials() {
    }

    public static String maskedIn(String address) {
        int lastAt = address.lastIndexOf('@');
        return lastAt < 0 ? address : schemeBefore(address, lastAt) + MASK + address.substring(lastAt);
    }

    private static String schemeBefore(String address, int end) {
        int schemeEnd = address.indexOf(SCHEME_END);
        boolean named = schemeEnd > 0 && schemeEnd < end && isAScheme(address.substring(0, schemeEnd));
        return named ? address.substring(0, schemeEnd + SCHEME_END.length()) : "";
    }

    private static boolean isAScheme(String word) {
        return Character.isLetter(word.charAt(0)) && word.chars().allMatch(next -> Character.isLetterOrDigit(next) || "+.-".indexOf(next) >= 0);
    }
}
