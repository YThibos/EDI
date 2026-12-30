package io.github.ythibos.edi.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.mock.http.MockHttpOutputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.access.CallerFirings;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class JsonAnswersTest {

    @TempDir
    private Path directory;

    private TestHome home;
    private UnwrittenAnswers unwritten;
    private JsonAnswers answers;

    @BeforeEach
    void answerACall() throws IOException {
        home = TestHome.in(directory);
        unwritten = new UnwrittenAnswers(new CallerFirings(home.firedRules(), home.clock()), home.firedRules(), home.ruleReport(), home.clock());
        answers = new JsonAnswers(JsonMapper.builder().build(), unwritten);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest("GET", "/api/tasks/fit-lamp")));
    }

    @AfterEach
    void endTheCall() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordsAnAnswerTheNativeImageCannotWriteAndShowsItForADay() {
        Instant failed = home.clock().now();

        assertThatThrownBy(() -> answers.write(new LampWithoutItsMetadata("lit"), MediaType.APPLICATION_JSON, new MockHttpOutputMessage()))
                .isInstanceOf(LinkageError.class);
        UnwrittenAnswers.Recent shown = unwritten.inTheLastDay().orElseThrow();
        home.clock().advance(Duration.ofDays(1).plusMinutes(1));

        assertThat(shown).isEqualTo(new UnwrittenAnswers.Recent(1, failed));
        assertThat(unwritten.inTheLastDay()).isEmpty();
    }

    @Test
    void recordsAnAnswerJacksonCannotWrite() {
        assertThatThrownBy(() -> answers.write(new LampThatFails("lit"), MediaType.APPLICATION_JSON, new MockHttpOutputMessage()))
                .isInstanceOf(HttpMessageNotWritableException.class);

        assertThat(unwritten.inTheLastDay()).map(UnwrittenAnswers.Recent::answers).contains(1L);
    }

    @Test
    void recordsAnAnswerWrittenOutsideACallAsTheCores() {
        RequestContextHolder.resetRequestAttributes();

        assertThatThrownBy(() -> answers.write(new LampThatFails("lit"), MediaType.APPLICATION_JSON, new MockHttpOutputMessage()))
                .isInstanceOf(HttpMessageNotWritableException.class);

        assertThat(unwritten.inTheLastDay()).map(UnwrittenAnswers.Recent::answers).contains(1L);
        assertThat(home.jdbc().sql("select actor from rule_fired").query(String.class).single()).isEqualTo("core");
    }

    @Test
    void recordsNothingForAnAnswerItWrites() throws IOException {
        MockHttpOutputMessage written = new MockHttpOutputMessage();

        answers.write(new Lamp("lit"), MediaType.APPLICATION_JSON, written);

        assertThat(written.getBodyAsString()).isEqualTo("{\"state\":\"lit\"}");
        assertThat(unwritten.inTheLastDay()).isEmpty();
    }

    public record Lamp(String state) {
    }

    public record LampWithoutItsMetadata(String state) {

        @Override
        public String state() {
            throw new LinkageError("Record components not available for record class LampWithoutItsMetadata.");
        }
    }

    public record LampThatFails(String state) {

        @Override
        public String state() {
            throw new IllegalStateException("The lamp's state cannot be read.");
        }
    }
}
