package io.github.ythibos.edi.web.task;

import static io.github.ythibos.edi.web.RequestValues.required;

import io.github.ythibos.edi.domain.dispatch.CategoryId;

record TakeRequest(String category) {

    CategoryId categoryId() {
        return new CategoryId(required(category, "category"));
    }
}
