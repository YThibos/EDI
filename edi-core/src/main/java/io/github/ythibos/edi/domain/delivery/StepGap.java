package io.github.ythibos.edi.domain.delivery;

public record StepGap(int step, String breaks, String rewrite) {

    public String inWords() {
        return "step " + step + " after the merge " + breaks + ", so " + rewrite;
    }
}
