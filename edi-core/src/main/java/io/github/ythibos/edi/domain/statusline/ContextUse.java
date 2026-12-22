package io.github.ythibos.edi.domain.statusline;

public record ContextUse(int percentage) {

    private static final int HIGH_ABOVE = 80;

    public boolean isHigh() {
        return percentage > HIGH_ABOVE;
    }
}
