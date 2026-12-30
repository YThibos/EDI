package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.testing.DeliveryNotes;

class AdditionsStatementTest {

    private static final String NOTE = "report.md";
    private static final String STEPS = "## After the merge\n\nNothing.\n\n";
    private static final List<DecisionNumber> ANSWERED = List.of(new DecisionNumber(212), new DecisionNumber(214));
    private static final String SECTION = "the `## Added beyond the item` section of the delivery note report.md ";
    private static final String FORM = "the single line `Nothing.`, or one line `- D<n>: <what a person sees or uses>` per addition that names the answered"
            + " decision allowing it";

    @Test
    void findsNoStatementInANoteWithoutTheSection() {
        AdditionsStatement statement = statementIn(STEPS + "## What changed\n\n- The lamp is fitted.\n");

        assertThat(statement).isEqualTo(AdditionsStatement.UNWRITTEN);
        assertThat(statement.gapsIn(NOTE, ANSWERED)).containsExactly("the delivery note report.md has no `## Added beyond the item` section holding " + FORM);
    }

    @Test
    void takesTheSingleNothingLineAsAStatementThatNothingWasAdded() {
        AdditionsStatement statement = statementIn(STEPS + "## Added beyond the item\n\nNothing.\n\nworked: 2026-12-29T09:00 -> 2026-12-29T10:00 = 1h00m\n");

        assertThat(statement.lines()).containsExactly("Nothing.");
        assertThat(statement.gapsIn(NOTE, List.of())).isEmpty();
    }

    @Test
    void readsTheSectionWhateverTheCaseOfItsHeadingAndWhereverItStands() {
        AdditionsStatement statement = statementIn("## Added Beyond The Item\n\n- D212: the option --since on the report command\n\n" + STEPS);

        assertThat(statement.lines()).containsExactly("- D212: the option --since on the report command");
        assertThat(statement.gapsIn(NOTE, ANSWERED)).isEmpty();
    }

    @Test
    void acceptsOneListLinePerAdditionThatNamesAnAnsweredDecision() {
        AdditionsStatement statement = statementIn(STEPS + "## Added beyond the item\n\n- D212: the option --since on the report command\n"
                + "* D214: a column for the size on the board page\n");

        assertThat(statement.gapsIn(NOTE, ANSWERED)).isEmpty();
    }

    @Test
    void namesAnEmptySectionAndTheFormItTakes() {
        AdditionsStatement statement = statementIn(STEPS + "## Added beyond the item\n\n## What changed\n\n- The lamp is fitted.\n");

        assertThat(statement.gapsIn(NOTE, ANSWERED)).containsExactly(SECTION + "is empty, so write in it " + FORM);
    }

    @Test
    void namesEachLineOfAnotherFormAndTheFormItTakes() {
        AdditionsStatement statement = statementIn(STEPS + "## Added beyond the item\n\nThe captain allowed these:\n- D212 the option --since\n"
                + "- D212:\n- D0: a page\n- the option --since\n");

        assertThat(statement.gapsIn(NOTE, ANSWERED)).containsExactly(
                otherForm("The captain allowed these:"), otherForm("- D212 the option --since"), otherForm("- D212:"), otherForm("- D0: a page"),
                otherForm("- the option --since"));
    }

    @Test
    void takesNothingBesideAnAdditionAsALineOfAnotherForm() {
        AdditionsStatement statement = statementIn(STEPS + "## Added beyond the item\n\nNothing.\n- D212: the option --since on the report command\n");

        assertThat(statement.gapsIn(NOTE, ANSWERED)).containsExactly(otherForm("Nothing."));
    }

    @Test
    void namesEachLineWhoseDecisionIsNoAnsweredDecisionOfTheTask() {
        AdditionsStatement statement = statementIn(STEPS + "## Added beyond the item\n\n- D212: the option --since on the report command\n"
                + "- D213: a dimmer on the hall switch\n");

        assertThat(statement.gapsIn(NOTE, ANSWERED)).containsExactly(SECTION + "holds the line `- D213: a dimmer on the hall switch`, whose D213 is no"
                + " answered decision of this task, while a line `- D<n>: <what a person sees or uses>` names one; an addition whose question is still"
                + " open stays out of the change and out of the section");
    }

    private static AdditionsStatement statementIn(String note) {
        return DeliveryNotes.read(note).additions();
    }

    private static String otherForm(String line) {
        return SECTION + "holds the line `" + line + "`, which is neither the single line `Nothing.` nor a line `- D<n>: <what a person sees or uses>`";
    }
}
