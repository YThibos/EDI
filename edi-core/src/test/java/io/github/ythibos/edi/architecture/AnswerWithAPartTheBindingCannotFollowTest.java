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

class AnswerWithAPartTheBindingCannotFollowTest {

    private static final ArchRule EVERY_PART_FOLLOWED = noClasses().should(new AnswerWithAPartTheBindingCannotFollow());

    @Test
    void namesTheAnswerAndTheInterfaceItReachesThatIsNotSealed() {
        assertThatThrownBy(() -> EVERY_PART_FOLLOWED.check(new ClassFileImporter().importClasses(OpenAnswers.class)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("OpenAnswers.shipment answers " + List.class.getName() + "<" + Shipment.class.getName() + ">")
                .hasMessageContaining("which reaches " + Carrier.class.getName() + ", an interface that is not sealed");
    }

    @Test
    void namesTheAnswerAndTheClassItReachesThatIsNeitherARecordNorAnEnum() {
        assertThatThrownBy(() -> EVERY_PART_FOLLOWED.check(new ClassFileImporter().importClasses(ClassAnswers.class)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("ClassAnswers.manifest answers " + Manifest.class.getName())
                .hasMessageContaining("which reaches " + Cargo.class.getName() + ", a class that is neither a record nor an enum");
    }

    @Test
    void acceptsAnAnswerWhoseInterfacesAreSealed() {
        assertThatCode(() -> EVERY_PART_FOLLOWED.check(new ClassFileImporter().importClasses(SealedAnswers.class))).doesNotThrowAnyException();
    }

    interface Carrier {
    }

    record Van(String plate) implements Carrier {
    }

    record Shipment(Optional<Carrier> carrier) {
    }

    static final class Cargo {

        public String getWeight() {
            return "12 t";
        }
    }

    record Manifest(Cargo cargo) {
    }

    sealed interface Route permits Road, Rail {
    }

    record Road(String number) implements Route {
    }

    record Rail(String line) implements Route {
    }

    enum Gauge {
        STANDARD, NARROW
    }

    record Journey(Route route, Gauge gauge) {
    }

    @RestController
    static class OpenAnswers {

        @GetMapping("/shipments")
        List<Shipment> shipment() {
            return List.of(new Shipment(Optional.of(new Van("EDI-1"))));
        }
    }

    @RestController
    static class ClassAnswers {

        @GetMapping("/manifests")
        Manifest manifest() {
            return new Manifest(new Cargo());
        }
    }

    @RestController
    static class SealedAnswers {

        @GetMapping("/journeys")
        Journey journey() {
            return new Journey(new Road("A1"), Gauge.STANDARD);
        }
    }
}
