package io.github.ythibos.edi.web;

import java.io.IOException;
import java.util.Map;

import org.springframework.core.ResolvableType;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;

import tools.jackson.databind.json.JsonMapper;

final class JsonAnswers extends JacksonJsonHttpMessageConverter {

    private final UnwrittenAnswers unwritten;

    JsonAnswers(JsonMapper json, UnwrittenAnswers unwritten) {
        super(json);
        this.unwritten = unwritten;
    }

    @Override
    protected void writeInternal(Object answer, ResolvableType type, HttpOutputMessage output, Map<String, Object> hints) throws IOException {
        try {
            super.writeInternal(answer, type, output, hints);
        } catch (RuntimeException | Error failure) {
            unwritten.record(answer, failure);
            throw failure;
        }
    }
}
