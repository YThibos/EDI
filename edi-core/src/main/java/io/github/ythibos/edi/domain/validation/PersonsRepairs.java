package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.LabelChange;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.publish.RequestText;

public record PersonsRepairs(Optional<Publication> lastPublished) {

    public RequestText keptIn(RequestText composed, RequestText onTheForge) {
        return keepsTheTitle(composed.title(), onTheForge.title()) ? new RequestText(onTheForge.title(), composed.description()) : composed;
    }

    public LabelChange labelChange(ReleaseLabels releaseLabels, String composed, List<String> onTheForge) {
        List<String> carried = releaseLabels.among(onTheForge);
        return keepsTheLabel(composed, carried) ? LabelChange.NONE : LabelChange.replacing(carried, composed);
    }

    private boolean keepsTheTitle(String composed, String onTheForge) {
        return !onTheForge.isBlank() && lastPublished.map(last -> last.composed().title()).filter(composed::equals).isPresent();
    }

    private boolean keepsTheLabel(String composed, List<String> carried) {
        return !carried.isEmpty() && lastPublished.flatMap(Publication::releaseLabel).filter(last -> !last.equals(composed)).isEmpty();
    }
}
