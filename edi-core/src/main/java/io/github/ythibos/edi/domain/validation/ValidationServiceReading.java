package io.github.ythibos.edi.domain.validation;

public sealed interface ValidationServiceReading {

    record NotInstalled() implements ValidationServiceReading {
    }

    record Installed(String service, ProxySettings proxies) implements ValidationServiceReading {
    }

    record Unreadable(String reason) implements ValidationServiceReading {
    }
}
