package io.github.ythibos.edi.web.task;

import static io.github.ythibos.edi.web.RequestValues.required;

record TitleRequest(String title) {

    String text() {
        return required(title, "title");
    }
}
