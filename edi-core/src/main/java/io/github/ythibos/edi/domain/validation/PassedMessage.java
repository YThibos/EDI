package io.github.ythibos.edi.domain.validation;

public record PassedMessage(Validation validation) {

    public boolean isDue() {
        return validation.isOfRecord() && validation.passed();
    }

    public String text() {
        String passed = validation.id() + " passed at " + validation.head();
        if (validation.publishes()) {
            return passed + ": I published that head and " + whereItsRequestStands() + ".\n"
                    + "Report done with the merge request's full URL once your delivery note holds, and commit nothing more unless a message sends you back.";
        }
        return passed + ".\nDeliver as your brief says, and report done once your delivery note holds.";
    }

    private String whereItsRequestStands() {
        return validation.checks().findings().isEmpty()
                ? "marked its merge request ready for review"
                : "left its merge request a draft, since a person put it back to draft on the forge";
    }
}
