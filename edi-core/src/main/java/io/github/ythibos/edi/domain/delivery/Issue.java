package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Objects;

public record Issue(int number, String url, String state, String author, List<String> labels, String title, String description, List<Remark> remarks) {

    public Issue {
        Objects.requireNonNull(title, "An issue has a title.");
        labels = List.copyOf(labels);
        remarks = List.copyOf(remarks);
    }
}
