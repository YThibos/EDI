package io.github.ythibos.edi.speech;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.file.Files;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@NeedsSpeechFiles
@ExtendWith(NeedsGraphicsCard.Condition.class)
public @interface NeedsGraphicsCard {

    final class Condition implements ExecutionCondition {

        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            if (InstalledSpeech.given().filter(files -> Files.isDirectory(files.cuda())).isEmpty()) {
                return ConditionEvaluationResult.disabled("no cuda part among the speech files");
            }
            return InstalledSpeech.graphicsCardDriverPresent()
                    ? ConditionEvaluationResult.enabled("a graphics card driver and the cuda part are installed")
                    : ConditionEvaluationResult.disabled("no graphics card driver: libcuda.so.1 does not load");
        }
    }
}
