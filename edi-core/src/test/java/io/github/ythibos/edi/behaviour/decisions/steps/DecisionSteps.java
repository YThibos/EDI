package io.github.ythibos.edi.behaviour.decisions.steps;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.ythibos.edi.behaviour.decisions.steps.PlayedEdi.GivenByTheCaptain;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.testing.Cards;

public class DecisionSteps {

    private final Scene scene;

    public DecisionSteps(Scene scene) {
        this.scene = scene;
    }

    @ParameterType("[A-Z]")
    public OptionKey option(String letter) {
        return OptionKey.parse(letter);
    }

    @ParameterType("D\\d+")
    public DecisionNumber number(String number) {
        return DecisionNumber.parse(number);
    }

    @Given("the task {string}")
    public void theTask(String task) {
        scene.edi().takesIn(task);
    }

    @When("EDI asks {string} about {string}")
    public void ediAsks(String question, String task) {
        scene.asked(question, scene.edi().asks(task, Cards.card(question)));
    }

    @When("EDI asks {string} about {string} with the options:")
    public void ediAsksWithTheOptions(String question, String task, Map<String, String> options) {
        scene.asked(question, scene.edi().asks(task, cardOffering(question, options)));
    }

    @When("the captain answers {string} with option {option}")
    public void theCaptainAnswers(String question, OptionKey option) {
        scene.edi().isAnswered(numbered(question), option, option.toString());
    }

    @When("the captain answers {string} in these words:")
    public void theCaptainAnswersInWords(String question, String words) {
        scene.edi().isAnswered(numbered(question), null, words);
    }

    @When("the captain tries to answer {string} with option {option}")
    public void theCaptainTriesToAnswer(String question, OptionKey option) {
        scene.tries(() -> theCaptainAnswers(question, option));
    }

    @When("the captain tries to answer the question about {string} with option {option}")
    public void theCaptainTriesToAnswerTheQuestionAbout(String task, OptionKey option) {
        scene.tries(() -> scene.edi().isAnswered(task, option, option.toString()));
    }

    @Then("EDI refuses with {string}")
    public void ediRefusesWith(String reason) {
        assertThat(scene.refusal()).startsWith(reason);
    }

    @Then("the captain's list holds {string}")
    public void theCaptainsListHolds(String question) {
        assertThat(scene.edi().questionsOnTheCaptainsList()).containsExactly(question);
    }

    @Then("the captain's list is empty")
    public void theCaptainsListIsEmpty() {
        assertThat(scene.edi().questionsOnTheCaptainsList()).isEmpty();
    }

    @Then("{string} waits for an answer")
    public void waitsForAnAnswer(String task) {
        assertThat(scene.edi().waitsForAnAnswer(task)).isTrue();
    }

    @Then("{string} no longer waits")
    public void noLongerWaits(String task) {
        assertThat(scene.edi().waitsForAnAnswer(task)).isFalse();
    }

    @Then("{string} is {number}")
    public void isNumbered(String question, DecisionNumber number) {
        assertThat(scene.numberOf(question)).isEqualTo(number);
    }

    @Then("the answer to {string} chooses option {option}")
    public void theAnswerChooses(String question, OptionKey option) {
        assertThat(answerTo(question).option()).isEqualTo(option);
    }

    @Then("the answer to {string} chooses no option and reads:")
    public void theAnswerReads(String question, String words) {
        assertThat(answerTo(question)).isEqualTo(new GivenByTheCaptain(null, words));
    }

    private static DecisionCard cardOffering(String question, Map<String, String> options) {
        List<DecisionOption> offered = options.entrySet().stream()
                .map(option -> new DecisionOption(OptionKey.parse(option.getKey()), option.getValue()))
                .toList();
        return new DecisionCard(question, "", offered, new Recommendation(offered.getFirst().key(), "it is enough"));
    }

    private String numbered(String question) {
        return scene.numberOf(question).toString();
    }

    private GivenByTheCaptain answerTo(String question) {
        return scene.edi().answerTo(scene.numberOf(question));
    }
}
