package io.github.ythibos.edi.behaviour.face;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.application.visor.ShowTheVisor;
import io.github.ythibos.edi.behaviour.decisions.application.EdiAtTheApplicationLayer;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;

public class FaceSteps {

    private static final String PICTURE = "visor/speaking.png";

    private final EdiAtTheApplicationLayer edi;
    private final RecordingSpeech speech = new RecordingSpeech(TestHome.START);
    private ShowTheVisor visor;

    public FaceSteps(EdiAtTheApplicationLayer edi) {
        this.edi = edi;
    }

    @Given("a picture of EDI speaking")
    public void aPictureOfEdiSpeaking() throws IOException {
        edi.home().writing(PICTURE, "a plain placeholder");
        Files.writeString(theHome().machineProfile(), "\nvisor:\n  pictures:\n    speaking: " + PICTURE + "\n", StandardOpenOption.APPEND);
        visor = edi.home().speakingThrough(speech).showTheVisor();
    }

    @Given("the picture of EDI speaking is gone")
    public void thePictureOfEdiSpeakingIsGone() throws IOException {
        Files.delete(theHome().root().resolve(PICTURE));
    }

    @When("EDI starts to read a reply aloud")
    public void ediStartsToReadAReplyAloud() {
        speech.enters(SpeechCondition.SPEAKING);
    }

    @When("the reply has been read to its end")
    public void theReplyHasBeenReadToItsEnd() {
        speech.enters(SpeechCondition.IDLE);
    }

    @When("the reading breaks off")
    public void theReadingBreaksOff() {
        speech.enters(SpeechCondition.ERROR);
    }

    @When("EDI stops")
    public void ediStops() {
        visor.coreStopping();
    }

    @Then("the face shows EDI speaking")
    public void theFaceShowsEdiSpeaking() throws IOException {
        assertThat(shownByTheFace()).isEqualTo("speaking");
    }

    @Then("the face shows that a question waits")
    public void theFaceShowsThatAQuestionWaits() throws IOException {
        assertThat(shownByTheFace()).isEqualTo("question");
    }

    @Then("the face shows that all is quiet")
    public void theFaceShowsThatAllIsQuiet() throws IOException {
        assertThat(shownByTheFace()).isEqualTo("idle");
    }

    @After
    public void theFaceIsPutAway() {
        if (visor != null) {
            visor.close();
        }
    }

    private String shownByTheFace() throws IOException {
        visor.show();
        return Files.readString(theHome().visorState()).strip();
    }

    private EdiHome theHome() {
        return edi.home().home();
    }
}
