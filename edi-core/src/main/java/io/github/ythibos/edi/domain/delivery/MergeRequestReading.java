package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Objects;

import io.github.ythibos.edi.domain.publish.RequestText;

public record MergeRequestReading(MergeRequestView request, String author, RequestText text, List<CheckOnTheHead> checks, List<Remark> remarks) {

    public MergeRequestReading {
        Objects.requireNonNull(request, "A merge request is read as the forge shows it.");
        Objects.requireNonNull(text, "A merge request has a title and a description.");
        checks = List.copyOf(checks);
        remarks = List.copyOf(remarks);
    }
}
