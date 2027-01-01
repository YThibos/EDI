package io.github.ythibos.edi.domain.validation;

public record CutOffMessage(Validation validation, Reviewer reviewer) {

    public String text() {
        return "My " + reviewer.kind().work() + " of " + validation.id() + " at " + validation.head() + " was cut off twice: "
                + reviewer.cutOff().reason() + ".\n"
                + "I recorded the validation as failed for that reason, not for your change, so you may run edi validate again at the same head.";
    }
}
