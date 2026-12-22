package io.github.ythibos.edi.domain.validation;

import java.util.regex.Pattern;

public final class ProxyCredentials {

    private static final Pattern CREDENTIALS = Pattern.compile("^([A-Za-z][A-Za-z0-9+.-]*://)?.*@", Pattern.DOTALL);
    private static final String MASK = "***";

    private ProxyCredentials() {
    }

    public static String maskedIn(String address) {
        return CREDENTIALS.matcher(address).replaceFirst("$1" + MASK + "@");
    }
}
