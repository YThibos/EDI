package io.github.ythibos.edi.adapter.registry;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.github.ythibos.edi.domain.delivery.ReleaseLabels;

@JsonIgnoreProperties(ignoreUnknown = true)
record RegisteredReleaseLabels(List<String> oneOf, @JsonProperty("default") String byDefault) {

    ReleaseLabels asReleaseLabels() {
        return new ReleaseLabels(Objects.requireNonNullElse(oneOf, List.of()), byDefault);
    }
}
