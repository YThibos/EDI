package io.github.ythibos.edi.domain.primary;

public enum RecordedSource {
    TYPED_BY_A_PERSON,
    NOT_YET_WRITTEN,
    NOT_RECORDED,
    ANOTHER_SOURCE,
    SCHEDULED_TASK;

    public RecordedSource orTheMoreDoubtful(RecordedSource other) {
        return other.compareTo(this) > 0 ? other : this;
    }
}
