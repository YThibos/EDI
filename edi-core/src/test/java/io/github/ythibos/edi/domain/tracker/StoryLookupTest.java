package io.github.ythibos.edi.domain.tracker;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.project.WorkKey;

class StoryLookupTest {

    private static final WorkKey LAMPS = WorkKey.parse("SVC-40");
    private static final String STORY = "key: SVC-40\ntitle: Harbour lamps\n";

    @Test
    void findsTheStoryFileNamedAfterTheKeyWhateverItsTitleSuffix() {
        Map<String, String> files = Map.of("stories/SVC-40-harbour-lamps.md", STORY, "stories/SVC-41.md", "key: SVC-41\n");

        assertThat(StoryLookup.of(LAMPS, files.keySet(), files::get)).isEqualTo(new StoryLookup.Found("stories/SVC-40-harbour-lamps.md", STORY));
    }

    @Test
    void neverTakesTheStoryOfAKeyThatOnlyStartsWithTheSameDigits() {
        Map<String, String> files = Map.of("stories/SVC-400.md", "key: SVC-400\n", "stories/SVC-40a.md", "key: SVC-40\n", "stories/SVC-40.txt", STORY);

        assertThat(StoryLookup.of(LAMPS, files.keySet(), files::get))
                .isEqualTo(new StoryLookup.Unusable("no story file in the story directory is named after SVC-40"));
    }

    @Test
    void refusesAFileWhoseKeyLineNamesAnotherTicket() {
        Map<String, String> files = Map.of("stories/SVC-40.md", "key: SVC-41\n");

        assertThat(StoryLookup.of(LAMPS, files.keySet(), files::get))
                .isEqualTo(new StoryLookup.Unusable("stories/SVC-40.md is named after SVC-40 but carries the key SVC-41"));
    }

    @Test
    void refusesAFileWithoutAKeyLine() {
        Map<String, String> files = Map.of("stories/SVC-40.md", "Harbour lamps\n");

        assertThat(StoryLookup.of(LAMPS, files.keySet(), files::get))
                .isEqualTo(new StoryLookup.Unusable("stories/SVC-40.md carries no key line, so it is not known to be the story of SVC-40"));
    }

    @Test
    void refusesSeveralFilesNamedAfterTheKey() {
        List<String> paths = List.of("stories/SVC-40.md", "stories/old/SVC-40.md");

        assertThat(StoryLookup.of(LAMPS, paths, _ -> STORY))
                .isEqualTo(new StoryLookup.Unusable("several story files are named after SVC-40: stories/SVC-40.md, stories/old/SVC-40.md"));
    }
}
