package io.github.ythibos.edi.behaviour;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClasspathResource;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.TestTag;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Events;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import io.github.ythibos.edi.testing.RepositoryRoot;

class BehaviourGuardsTheBuildTest {

    private static final int MOST_SCENARIOS_OVER_HTTP = 2;
    private static final List<String> MODULES = List.of("edi-console", "edi-core", "edi-cli", "edi-speech");

    @Test
    void failsOnAScenarioThatDoesNotHold() {
        played("behaviour-that-fails/a-scenario-that-does-not-hold.feature").assertStatistics(played -> played.started(1).failed(1));
    }

    @Test
    void failsOnAStepWithoutADefinition() {
        Events played = played("behaviour-that-fails/a-step-without-a-definition.feature");

        played.assertStatistics(statistics -> statistics.started(1).failed(1));
        assertThat(played.failed().stream().map(Object::toString)).singleElement().asString().contains("the lamp burns");
    }

    @Test
    void givesEveryScenarioANameOfItsOwnSoThatACriterionCanNameIt() {
        assertThat(scenarios()).extracting(TestDescriptor::getDisplayName).isNotEmpty().doesNotHaveDuplicates();
    }

    @Test
    void playsAtMostTwoScenariosOverHttp() {
        assertThat(scenarios()).filteredOn(scenario -> scenario.getTags().contains(TestTag.create("over-http")))
                .hasSizeBetween(1, MOST_SCENARIOS_OVER_HTTP);
    }

    @Test
    void keepsCucumberOutOfTheInstalledPrograms() {
        assertThat(MODULES).flatExtracting(BehaviourGuardsTheBuildTest::scopesOfCucumberIn).isNotEmpty().containsOnly("test");
    }

    private static Events played(String feature) {
        return EngineTestKit.engine("cucumber")
                .configurationParameter(GLUE_PROPERTY_NAME,
                        "io.github.ythibos.edi.behaviour.decisions.steps,io.github.ythibos.edi.behaviour.decisions.application")
                .selectors(selectClasspathResource(feature))
                .execute()
                .testEvents();
    }

    private static List<? extends TestDescriptor> scenarios() {
        return EngineTestKit.engine("cucumber").selectors(selectPackage("behaviour")).discover().getEngineDescriptor().getDescendants().stream()
                .filter(TestDescriptor::isTest)
                .toList();
    }

    private static List<String> scopesOfCucumberIn(String module) {
        Element project = pomOf(RepositoryRoot.path().resolve(module).resolve("pom.xml"));
        return elements(project, "dependency").filter(dependency -> "io.cucumber".equals(textOf(dependency, "groupId")))
                .map(dependency -> textOf(dependency, "scope"))
                .toList();
    }

    private static Element pomOf(Path pom) {
        try (var content = Files.newInputStream(pom)) {
            return DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().parse(content).getDocumentElement();
        } catch (IOException | SAXException | ParserConfigurationException unreadable) {
            throw new IllegalStateException(pom + " cannot be read.", unreadable);
        }
    }

    private static String textOf(Element dependency, String name) {
        return elements(dependency, name).map(Element::getTextContent).findFirst().orElse("compile");
    }

    private static Stream<Element> elements(Element parent, String name) {
        NodeList found = parent.getElementsByTagName(name);
        return Stream.iterate(0, position -> position < found.getLength(), position -> position + 1).map(found::item).map(Element.class::cast);
    }
}
