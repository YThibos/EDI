package io.github.ythibos.edi.domain.validation;

public record ValidationId(long value) {

    public ValidationId {
        if (value < 1) {
            throw new IllegalArgumentException("A validation is numbered from 1: " + value);
        }
    }

    @Override
    public String toString() {
        return "validation " + value;
    }
}
