package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.testing.DeliveryNotes;

class AccountedCriteriaTest {

    private static final NumberedCriteria THREE = new NumberedCriteria(List.of("The lamp lights.", "The switch dims it.", "The shade is brass."));
    private static final String SECTION = "the `## Acceptance criteria` section of the delivery note report.md ";
    private static final String FORM = ", so give each a line `<number>. <the test or the command that shows it>`, or `<number>. Not met: <why>`";

    @Test
    void findsNoGapWhenEveryCriterionHasItsTestItsCommandOrTheReasonItIsNotMet() {
        AccountedCriteria accounted = accountedIn("1. `LampTest.lights`\n2. `lamp dim --check` prints `dimmed`\n3. Not met: the brass is out of stock\n");

        assertThat(accounted.gapsIn("report.md")).isEmpty();
        assertThat(accounted.notMet()).singleElement().satisfies(line -> {
            assertThat(line.criterion()).isEqualTo(3);
            assertThat(line.reasonNotMet()).isEqualTo("the brass is out of stock");
        });
    }

    @Test
    void namesEveryNumberWithoutALineInOneGap() {
        assertThat(accountedIn("2. `DimmerTest`\n").gapsIn("report.md")).containsExactly(SECTION + "has no line for criteria 1 and 3 of the item" + FORM);
        assertThat(accountedIn("1. `LampTest`\n3. `ShadeTest`\n").gapsIn("report.md")).containsExactly(SECTION + "has no line for criterion 2 of the item" + FORM);
    }

    @Test
    void namesEveryNumberWhenTheNoteHasNoSection() {
        AccountedCriteria accounted = new AccountedCriteria(THREE, DeliveryNotes.read("## What changed\n\n1. The lamp.\n").criteriaAccount());

        assertThat(accounted.gapsIn("report.md")).containsExactly(SECTION + "has no line for criteria 1, 2 and 3 of the item" + FORM);
    }

    @Test
    void asksForTheReasonOfACriterionNotMet() {
        assertThat(accountedIn("1. `LampTest`\n2. Not met\n3. **Not met**: \n").gapsIn("report.md"))
                .containsExactly(SECTION + "reports criteria 2 and 3 as not met without a reason, so write `<number>. Not met: <why>`");
    }

    @Test
    void readsALineWhateverTheMarkAroundItsNumberAndJoinsTheLinesThatContinueIt() {
        CriteriaAccount account = DeliveryNotes.read("## Acceptance Criteria\n\n- 1) `LampTest`\n- 2: not met - the dimmer\n  is out of stock\n").criteriaAccount();

        assertThat(account.linesOn(1)).extracting(CriteriaAccount.Line::account).containsExactly("`LampTest`");
        assertThat(account.linesOn(2)).extracting(CriteriaAccount.Line::reasonNotMet).containsExactly("the dimmer is out of stock");
    }

    @Test
    void takesNoNumberInsideTheEvidenceOfOneCriterionAsTheLineOfAnother() {
        assertThat(accountedIn("1. Shown by:\n   1. `LampTest`\n   2. `HallTest`\n3. `ShadeTest`\n").gapsIn("report.md"))
                .containsExactly(SECTION + "has no line for criterion 2 of the item" + FORM);
        assertThat(accountedIn("1. `lamp dim --check` prints:\n\n```\n2. dimmed\n```\n\n3. `ShadeTest`\n").gapsIn("report.md"))
                .containsExactly(SECTION + "has no line for criterion 2 of the item" + FORM);
    }

    @Test
    void takesAnEvidenceThatOnlyMentionsTheWordsAsMet() {
        assertThat(accountedIn("1. `LampTest` shows the lamp when its limit is not met\n2. `DimmerTest`\n3. `ShadeTest`\n").notMet()).isEmpty();
    }

    @Test
    void asksNothingOfAnItemWithoutNumberedCriteria() {
        AccountedCriteria accounted = new AccountedCriteria(NumberedCriteria.NONE, CriteriaAccount.UNWRITTEN);

        assertThat(accounted.isAskedFor()).isFalse();
        assertThat(accounted.gapsIn("report.md")).isEmpty();
    }

    private static AccountedCriteria accountedIn(String section) {
        return new AccountedCriteria(THREE, DeliveryNotes.read("## Acceptance criteria\n\n" + section).criteriaAccount());
    }
}
