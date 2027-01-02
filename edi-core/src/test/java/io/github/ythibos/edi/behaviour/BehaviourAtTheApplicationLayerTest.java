package io.github.ythibos.edi.behaviour;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.JUNIT_PLATFORM_NAMING_STRATEGY_PROPERTY_NAME;

import org.junit.platform.suite.api.AfterSuite;
import org.junit.platform.suite.api.BeforeSuite;
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectPackages;
import org.junit.platform.suite.api.Suite;

import io.github.ythibos.edi.behaviour.played.PlayedScenarios;

@Suite
@IncludeEngines("cucumber")
@SelectPackages("behaviour")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.ythibos.edi.behaviour.played,"
        + "io.github.ythibos.edi.behaviour.decisions.steps,io.github.ythibos.edi.behaviour.decisions.application,"
        + "io.github.ythibos.edi.behaviour.face,io.github.ythibos.edi.behaviour.urgent,io.github.ythibos.edi.behaviour.speech")
@ConfigurationParameter(key = JUNIT_PLATFORM_NAMING_STRATEGY_PROPERTY_NAME, value = "long")
class BehaviourAtTheApplicationLayerTest {

    @BeforeSuite
    static void startCounting() {
        PlayedScenarios.startCounting();
    }

    @AfterSuite
    static void failWhenNoScenarioWasPlayed() {
        PlayedScenarios.requireAtLeastOne();
    }
}
