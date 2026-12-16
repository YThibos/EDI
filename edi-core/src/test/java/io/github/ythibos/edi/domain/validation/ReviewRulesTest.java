package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.testing.RepositoryRoot;

class ReviewRulesTest {

    private static final ReviewRules RULES = ReviewRules.read("""
            # Review rules

            Text before the first section applies nowhere.

            ## Everywhere

            One sentence to a line.

            ## `docs/decisions/**`

            A decision keeps its history.

            ## `**/*.java`, `pom.xml`

            No explanatory comments.

            ## `ops/*.mjs`

            Scripts run on Node.

            ## `empty/**`

            """, "abc123");

    @Test
    void readsEachSectionUnderItsHeadingAndSkipsTheEmptyOnes() {
        assertThat(RULES.commit()).isEqualTo("abc123");
        assertThat(RULES.sections()).extracting(ReviewRules.Section::heading)
                .containsExactly("Everywhere", "`docs/decisions/**`", "`**/*.java`, `pom.xml`", "`ops/*.mjs`");
        assertThat(RULES.sections().getFirst().rules()).isEqualTo("One sentence to a line.");
    }

    @Test
    void appliesASectionToTheChangedPathsItsGlobsMatchAndEverywhereToEveryChange() {
        assertThat(headingsApplyingTo("README.md")).containsExactly("Everywhere");
        assertThat(headingsApplyingTo("docs/decisions/validations.md")).containsExactly("Everywhere", "`docs/decisions/**`");
        assertThat(headingsApplyingTo("Lamp.java")).containsExactly("Everywhere", "`**/*.java`, `pom.xml`");
        assertThat(headingsApplyingTo("edi-core/src/main/java/Lamp.java")).containsExactly("Everywhere", "`**/*.java`, `pom.xml`");
        assertThat(headingsApplyingTo("edi-cli/pom.xml")).containsExactly("Everywhere");
        assertThat(headingsApplyingTo("ops/backlog/pickup.mjs")).containsExactly("Everywhere");
        assertThat(headingsApplyingTo("ops/release.mjs")).containsExactly("Everywhere", "`ops/*.mjs`");
    }

    @Test
    void holdsNoRuleWithoutAFile() {
        assertThat(ReviewRules.NONE.commit()).isNull();
        assertThat(ReviewRules.NONE.applyingTo(List.of("Lamp.java"))).isEmpty();
    }

    @Test
    void keepsThisRepositorysRulesInSectionsTheReviewerApplies() throws IOException {
        ReviewRules repository = ReviewRules.read(Files.readString(RepositoryRoot.path().resolve(ReviewRules.FILE)), "head");

        assertThat(repository.sections()).extracting(ReviewRules.Section::heading)
                .containsExactly("Everywhere", "`docs/decisions/**`", "`**/*.java`", "`**/*.java`, `**/*.ts`, `**/*.mts`");
        assertThat(repository.applyingTo(List.of("edi-core/src/main/java/io/github/ythibos/edi/Edi.java"))).extracting(ReviewRules.Section::heading)
                .containsExactly("Everywhere", "`**/*.java`", "`**/*.java`, `**/*.ts`, `**/*.mts`");
        assertThat(repository.applyingTo(List.of("edi-console/src/app/app.ts"))).extracting(ReviewRules.Section::heading)
                .containsExactly("Everywhere", "`**/*.java`, `**/*.ts`, `**/*.mts`");
        assertThat(repository.applyingTo(List.of("edi-console/vitest-base.config.mts"))).extracting(ReviewRules.Section::heading)
                .containsExactly("Everywhere", "`**/*.java`, `**/*.ts`, `**/*.mts`");
    }

    private static List<String> headingsApplyingTo(String path) {
        return RULES.applyingTo(List.of(path)).stream().map(ReviewRules.Section::heading).toList();
    }
}
