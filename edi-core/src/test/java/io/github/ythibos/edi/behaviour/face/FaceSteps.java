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
import io.github.ythibos.edi.adapter.speech.SpeechChanged;
import io.github.ythibos.edi.application.visor.ShowTheVisor;
import io.github.ythibos.edi.behaviour.decisions.application.EdiAtTheApplicationLayer;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.testing.ObservedVisorFile;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;

public class FaceSteps {

    private static final String PICTURE = "visor/speaking.png";

    private final EdiAtTheApplicationLayer edi;
    private final RecordingSpeech speech = new RecordingSpeech(TestHome.START);
    private ObservedVisorFile file;
    private ShowTheVisor visor;

    public FaceSteps(EdiAtTheApplicationLayer edi) {
        this.edi = edi;
    }

    @Given("a picture of EDI speaking")
    public void aPictureOfEdiSpeaking() throws IOException {
        edi.home().writing(PICTURE, "a plain placeholder");
        Files.writeString(theHome().machineProfile(), "\nvisor:\n  pictures:\n    speaking: " + PICTURE + "\n", StandardOpenOption.APPEND);
        file = new ObservedVisorFile(theHome());
        visor = edi.home().speakingThrough(speech).showTheVisorWriting(file);
    }

    @Given("the picture of EDI speaking is gone")
    public void thePictureOfEdiSpeakingIsGone() throws IOException {
        Files.delete(theHome().root().resolve(PICTURE));
    }

    @Given("EDI is reading a reply aloud")
    public void ediIsReadingAReplyAloud() throws InterruptedException {
        ediStartsToReadAReplyAloud();
        theFaceShowsEdiSpeaking();
    }

    @When("EDI starts to read a reply aloud")
    public void ediStartsToReadAReplyAloud() {
        theSpeechEnters(SpeechCondition.SPEAKING);
    }

    @When("the reply has been read to its end")
    public void theReplyHasBeenReadToItsEnd() {
        theSpeechEnters(SpeechCondition.IDLE);
    }

    @When("the reading breaks off")
    public void theReadingBreaksOff() {
        theSpeechEnters(SpeechCondition.ERROR);
    }

    @When("EDI stops")
    public void ediStops() {
        visor.coreStopping();
    }

    @Then("the face shows EDI speaking")
    public void theFaceShowsEdiSpeaking() throws InterruptedException {
        file.await(Visor.SPEAKING);
    }

    @Then("the face still shows EDI speaking")
    public void theFaceStillShowsEdiSpeaking() throws IOException {
        visor.show();
        assertThat(theHome().visorState()).hasContent("speaking");
    }

    @Then("the face shows that a question waits")
    public void theFaceShowsThatAQuestionWaits() throws InterruptedException {
        file.await(Visor.QUESTION);
    }

    @Then("the face shows that all is quiet")
    public void theFaceShowsThatAllIsQuiet() throws InterruptedException {
        file.await(Visor.IDLE);
    }

    @After
    public void theFaceIsPutAway() {
        if (visor != null) {
            visor.close();
        }
    }

    private EdiHome theHome() {
        return edi.home().home();
    }

    private void theSpeechEnters(SpeechCondition condition) {
        speech.enters(condition);
        visor.speechChanged(new SpeechChanged(condition));
    }
}
