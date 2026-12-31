package io.github.ythibos.edi.domain.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DenyListTest {

    private static final String COMMIT_ID = "0123456789abcdef";

    @Test
    void readsOneTermPerLineAndSkipsBlankLinesAndComments() {
        DenyList denyList = DenyList.machineWide("""
                # employer hosts
                  intranet.example \s

                jdoe
                """);

        assertThat(denyList.terms()).containsExactly(new DeniedTerm("deny-list", 2, "intranet.example"), new DeniedTerm("deny-list", 4, "jdoe"));
    }

    @Test
    void findsATermWhateverItsCaseInEveryPartOfACommit() {
        DenyList denyList = DenyList.machineWide("Intranet.Example\n");
        OutgoingCommit commit = new OutgoingCommit(
                COMMIT_ID,
                "J Doe <j@INTRANET.example>",
                "J Doe <j@intranet.example>",
                "Use the intranet.example mirror",
                List.of("docs/intranet.example/mirror.md", "docs/readme.md"),
                List.of(new AddedLine("docs/readme.md", 3, "url: https://intranet.EXAMPLE/repo")));

        List<PublishFinding> findings = denyList.findIn(new OutgoingChanges(List.of(commit)));

        assertThat(findings).extracting(PublishFinding::location).containsExactly(
                "author of commit 0123456",
                "committer of commit 0123456",
                "message of commit 0123456",
                "docs/intranet.example/mirror.md in commit 0123456",
                "docs/readme.md:3 in commit 0123456");
        assertThat(findings).allSatisfy(finding -> {
            assertThat(finding.rule()).isEqualTo(PublishRule.DENIED_TERM);
            assertThat(finding.reason()).isEqualTo("deny-list entry 1");
        });
    }

    @Test
    void findsTheHarnessOnlyAsAWordAndSaysWhatTheEntryNames() {
        DenyList denyList = DenyList.machineWide("EDI\n");

        for (String text : List.of("Checked with edi validate.", "`edi publish-check --range a..b`", "EDI's own check", "run by EDI")) {
            assertThat(denyList.termsIn(text)).as(text).singleElement().extracting(DeniedTerm::reason)
                    .isEqualTo("deny-list entry 1, the name of the harness or one of its commands");
        }
        assertThat(denyList.termsIn("The medium lamp of the credit editor")).isEmpty();
    }

    @Test
    void sparesOnlyTheTermsEqualToAProjectsOwnNamesWhateverTheirCase() {
        DenyList denyList = DenyList.machineWide("""
                forge.intranet.example
                keeper
                intranet.example
                keeper-two
                """);

        DenyList spared = denyList.sparing(new OwnNames(Set.of("Forge.Intranet.Example", "KEEPER")));

        assertThat(spared.terms()).containsExactly(new DeniedTerm("deny-list", 3, "intranet.example"), new DeniedTerm("deny-list", 4, "keeper-two"));
    }

    @Test
    void namesTheListAndTheNumberOfAnEntryOfANamedList() {
        DenyList lists = DenyList.machineWide("jdoe\n")
                .and(DenyList.named(new DenyListName("harbour-names"), "# the harbour\nbreakwater\n"));

        assertThat(lists.termsIn("jdoe fits the lamp on the Breakwater")).extracting(DeniedTerm::reason)
                .containsExactly("deny-list entry 1", "deny-list harbour-names entry 2");
    }

    @Test
    void holdsNoTermWhenItHoldsOnlyBlankLinesAndComments() {
        assertThat(DenyList.machineWide("# to be filled\n\n").holdsNoTerm()).isTrue();
        assertThat(DenyList.machineWide("jdoe\n").holdsNoTerm()).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"../machine.yaml", "Harbour", "harbour names", "-harbour", ".."})
    void refusesANameThatIsNoPlainFileName(String name) {
        assertThatThrownBy(() -> new DenyListName(name)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A deny-list is named in lower-case letters, digits and dashes, and " + name + " is not.");
    }

    @Test
    void findsNothingWhenTheListIsEmpty() {
        OutgoingCommit commit = new OutgoingCommit(COMMIT_ID, "a <a@b.c>", "a <a@b.c>", "message", List.of(), List.of());

        assertThat(DenyList.empty().findIn(new OutgoingChanges(List.of(commit)))).isEmpty();
    }
}
