package io.github.ythibos.edi.domain.exchange;

public record InstanceName(String value) {

    public InstanceName {
        if (value == null || value.isBlank() || value.strip().chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("An instance is named by its own branch of the exchange, one word such as desktop.");
        }
        value = value.strip();
    }

    @Override
    public String toString() {
        return value;
    }
}
