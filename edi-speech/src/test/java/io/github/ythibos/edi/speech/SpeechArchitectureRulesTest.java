package io.github.ythibos.edi.speech;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.ythibos.edi.speech", importOptions = ImportOption.DoNotIncludeTests.class)
class SpeechArchitectureRulesTest {

    @ArchTest
    static final ArchRule onlyTheBindingsCallNativeCode = noClasses()
            .that().resideOutsideOfPackages("..speech.espeak..", "..speech.world..", "..speech.kokoro..")
            .should().dependOnClassesThat().resideInAPackage("java.lang.foreign..")
            .because("espeak-ng, WORLD and ONNX Runtime are each reached through their own binding (speech-program)");

    @ArchTest
    static final ArchRule onlyKokoroUsesOnnxRuntime = noClasses()
            .that().resideOutsideOfPackage("..speech.kokoro..")
            .should().dependOnClassesThat().resideInAPackage("ai.onnxruntime..")
            .because("a second engine joins beside Kokoro without its callers knowing which runtime it uses (speech-program)");

    @ArchTest
    static final ArchRule theCharacterKnowsNoEngine = noClasses()
            .that().resideInAPackage("..speech.character..")
            .should().dependOnClassesThat().resideInAnyPackage("..speech.kokoro..", "..speech.espeak..")
            .because("the settled character shapes whatever any engine speaks (speech-program)");
}
