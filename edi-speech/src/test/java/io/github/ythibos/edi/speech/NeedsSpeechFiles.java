package io.github.ythibos.edi.speech;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.parallel.ResourceLock;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(NeedsSpeechFiles.Condition.class)
@ResourceLock("installed speech files")
public @interface NeedsSpeechFiles {

    final class Condition implements ExecutionCondition {

        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            return InstalledSpeech.given()
                    .map(files -> InstalledSpeech.installedForTheProcessor(files)
                            ? ConditionEvaluationResult.enabled("speech files in " + files.directory())
                            : ConditionEvaluationResult.disabled("no Kokoro model or espeak-ng in " + files.directory()))
                    .orElse(ConditionEvaluationResult.disabled("no speech files given: run with -D" + InstalledSpeech.FILES_PROPERTY + "=<EDI home>/speech"));
        }
    }
}
