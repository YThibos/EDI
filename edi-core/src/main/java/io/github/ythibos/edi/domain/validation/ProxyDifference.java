package io.github.ythibos.edi.domain.validation;

import java.util.Objects;

public record ProxyDifference(String variable, String serviceValue, String machineValue) {

    private static final String NOT_SET = "not set";

    public ProxyDifference {
        serviceValue = withoutCredentials(serviceValue);
        machineValue = withoutCredentials(machineValue);
    }

    public String sentence() {
        return differsInCredentialsOnly() ? credentialsSentence() : valuesSentence();
    }

    private boolean differsInCredentialsOnly() {
        return Objects.equals(serviceValue, machineValue);
    }

    private String credentialsSentence() {
        return variable + " is " + serviceValue + " in the service and on this machine, and the two addresses differ in their credentials only";
    }

    private String valuesSentence() {
        return variable + " is " + shown(serviceValue) + " in the service and " + shown(machineValue) + " on this machine";
    }

    private static String withoutCredentials(String value) {
        return value == null ? null : ProxyCredentials.maskedIn(value);
    }

    private static String shown(String value) {
        return value == null ? NOT_SET : value;
    }
}
