package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.visor.Expression;

@Tag("adapter")
class VisorPicturesTest {

    @TempDir
    private Path directory;

    @Test
    void showsNoExpressionWithoutAVisorSection() throws IOException {
        assertThat(picturesNamedBy("machine: laptop\n").showAnExpression()).isFalse();
    }

    @Test
    void showsAnExpressionWhosePictureIsThereForTenSecondsAndNoOther() throws IOException {
        VisorPictures pictures = picturesNamedBy("visor:\n  pictures:\n    smile: visor/smile.png\n    smirk: visor/missing.png\n    glance: ' '\n");
        written("home/visor/smile.png");

        assertThat(pictures.timeToShow(Expression.SMILE)).hasValue(Duration.ofSeconds(10));
        assertThat(pictures.timeToShow(Expression.SMIRK)).isEmpty();
        assertThat(pictures.timeToShow(Expression.GLANCE)).isEmpty();
        assertThat(pictures.showAnExpression()).isTrue();
    }

    @Test
    void showsAnExpressionForTheTimeTheMachineGivesAndAMessageBeingReadForTwoSeconds() throws IOException {
        VisorPictures pictures = picturesNamedBy("""
                visor:
                  shownFor: PT4S
                  pictures:
                    reading: visor/reading.png
                    serious: %s
                """.formatted(written("elsewhere/serious.png")));
        written("home/visor/reading.png");

        assertThat(pictures.timeToShow(Expression.SERIOUS)).hasValue(Duration.ofSeconds(4));
        assertThat(pictures.timeToShow(Expression.READING)).hasValue(Duration.ofSeconds(2));
    }

    @Test
    void showsNoExpressionOnceTheyAreSwitchedOff() throws IOException {
        VisorPictures pictures = picturesNamedBy("visor:\n  expressions: false\n  pictures:\n    smile: visor/smile.png\n");
        written("home/visor/smile.png");

        assertThat(pictures.showAnExpression()).isFalse();
    }

    @Test
    void showsSpeakingWhenItsPictureIsThereWithTheExpressionsSwitchedOffToo() throws IOException {
        VisorPictures pictures = picturesNamedBy("visor:\n  expressions: false\n  pictures:\n    speaking: visor/speaking.png\n");
        boolean withoutTheFile = pictures.showSpeaking();
        written("home/visor/speaking.png");

        assertThat(withoutTheFile).isFalse();
        assertThat(pictures.showSpeaking()).isTrue();
        assertThat(pictures.showAnExpression()).isFalse();
    }

    @Test
    void showsNoSpeakingWithoutAPictureNamedForIt() throws IOException {
        assertThat(picturesNamedBy("visor:\n  pictures:\n    smile: visor/smile.png\n").showSpeaking()).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "shownFor: soon | visor.shownFor holds \"soon\", which is not a duration such as PT10S.",
            "shownFor: PT0S | visor.shownFor is PT0S, while an expression is shown for longer than no time.",
            "pictures: { grin: visor/grin.png } | \"grin\" is no picture of the visor; its pictures are reading, serious, smile, smirk, pleased, glance, speaking." })
    void refusesASettingItCannotFollow(String setting, String because) throws IOException {
        VisorPictures pictures = picturesNamedBy("visor:\n  " + setting + "\n");

        assertThatThrownBy(() -> pictures.timeToShow(Expression.SMILE)).isInstanceOf(InvalidConfiguration.class).hasMessageContaining(because);
    }

    private VisorPictures picturesNamedBy(String profile) throws IOException {
        EdiHome home = new EdiHome(directory.resolve("home"));
        Files.createDirectories(home.machineProfile().getParent());
        Files.writeString(home.machineProfile(), profile);
        return new VisorPictures(home, new MachineProfile(home));
    }

    private Path written(String file) throws IOException {
        Path picture = directory.resolve(file);
        Files.createDirectories(picture.getParent());
        return Files.writeString(picture, "a plain placeholder");
    }
}
