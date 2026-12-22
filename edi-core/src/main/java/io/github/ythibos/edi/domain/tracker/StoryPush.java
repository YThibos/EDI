package io.github.ythibos.edi.domain.tracker;

import io.github.ythibos.edi.domain.project.WorkKey;

public sealed interface StoryPush {

    WorkKey key();

    record Pushed(WorkKey key, String file) implements StoryPush {
    }

    record Skipped(WorkKey key, String because) implements StoryPush {
    }

    record Failed(WorkKey key, String because) implements StoryPush {
    }
}
