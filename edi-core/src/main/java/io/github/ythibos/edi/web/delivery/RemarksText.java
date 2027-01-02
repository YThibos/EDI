package io.github.ythibos.edi.web.delivery;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.delivery.Remark;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.Words;

@Component
class RemarksText {

    private static final String INDENT = "  ";

    private final Moments moments;

    RemarksText(Moments moments) {
        this.moments = moments;
    }

    String of(List<Remark> remarks) {
        return Words.counted("Comments", remarks.size()) + "\n" + remarks.stream().map(this::remark).collect(Collectors.joining());
    }

    static String description(String description) {
        return description.isBlank() ? "" : "\n" + description.strip() + "\n";
    }

    private String remark(Remark remark) {
        String heading = remark.author() + " at " + moments.minute(remark.at()) + remark.subject().map(about -> ", " + about).orElse("");
        return "\n" + heading + "\n" + (remark.text().isBlank() ? "" : Words.indented(remark.text().strip(), INDENT) + "\n");
    }
}
