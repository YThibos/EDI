package io.github.ythibos.edi.domain.publish;

public enum HandOutPart {
    COMPILED,
    UPSTREAM_LIBRARY,
    LICENCE;

    private static final String UPSTREAM_LIBRARIES = "lib/libonnxruntime";
    private static final String LICENCES = "licences/";
    private static final String LICENSE = "LICENSE";

    static HandOutPart of(String name) {
        if (name.startsWith(UPSTREAM_LIBRARIES)) {
            return UPSTREAM_LIBRARY;
        }
        return name.equals(LICENSE) || name.startsWith(LICENCES) ? LICENCE : COMPILED;
    }

    public boolean isScannedForSecrets() {
        return this != UPSTREAM_LIBRARY;
    }

    boolean isScannedForMachineTraces() {
        return this == COMPILED;
    }
}
