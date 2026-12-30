package io.github.ythibos.edi.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

class AnswerWithAnOpenInterfaceTest {

    private static final ArchRule NO_OPEN_INTERFACE = noClasses().should(new AnswerWithAnOpenInterface());

    @Test
    void namesTheAnswerAndTheInterfaceItReachesThatIsNotSealed() {
        assertThatThrownBy(() -> NO_OPEN_INTERFACE.check(new ClassFileImporter().importClasses(OpenAnswers.class)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("OpenAnswers.shipment answers " + List.class.getName() + "<" + Shipment.class.getName() + ">")
                .hasMessageContaining("which reaches " + Carrier.class.getName() + ", an interface that is not sealed");
    }

    @Test
    void acceptsAnAnswerWhoseInterfacesAreSealed() {
        assertThatCode(() -> NO_OPEN_INTERFACE.check(new ClassFileImporter().importClasses(SealedAnswers.class))).doesNotThrowAnyException();
    }

    interface Carrier {
    }

    record Van(String plate) implements Carrier {
    }

    record Shipment(Optional<Carrier> carrier) {
    }

    sealed interface Route permits Road, Rail {
    }

    record Road(String number) implements Route {
    }

    record Rail(String line) implements Route {
    }

    record Journey(Route route) {
    }

    @RestController
    static class OpenAnswers {

        @GetMapping("/shipments")
        List<Shipment> shipment() {
            return List.of(new Shipment(Optional.of(new Van("EDI-1"))));
        }
    }

    @RestController
    static class SealedAnswers {

        @GetMapping("/journeys")
        Journey journey() {
            return new Journey(new Road("A1"));
        }
    }
}
