package io.github.ythibos.edi.web.report;

import static io.github.ythibos.edi.web.RequestValues.required;

import io.github.ythibos.edi.domain.reply.TopicHeading;
import io.github.ythibos.edi.domain.reply.TopicHeadings;

record HeadingsRequest(String title, Integer number, String titlesByLine) {

    TopicHeadings headings() {
        return titlesByLine == null
                ? TopicHeadings.of(new TopicHeading(number, required(title, "title")))
                : TopicHeadings.numberedInOrder(titlesByLine);
    }
}
