package io.github.ythibos.edi.architecture;

import java.lang.reflect.Method;
import java.util.Optional;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import io.github.ythibos.edi.web.AnsweredTypes;

public final class AnswerWithAPartTheBindingCannotFollow extends ArchCondition<JavaClass> {

    public AnswerWithAPartTheBindingCannotFollow() {
        super("answer a call with a type that reaches a part the native binding cannot follow");
    }

    @Override
    public void check(JavaClass controller, ConditionEvents events) {
        for (Method answer : AnsweredTypes.answersOf(controller.reflect())) {
            for (Class<?> part : AnsweredTypes.reachedFrom(answer.getGenericReturnType())) {
                whyTheBindingCannotFollow(part)
                        .ifPresent(why -> events.add(SimpleConditionEvent.satisfied(controller, unfollowedPartOf(answer, part, why))));
            }
        }
    }

    private static Optional<String> whyTheBindingCannotFollow(Class<?> part) {
        if (part.isInterface()) {
            return part.isSealed() ? Optional.empty() : Optional.of("an interface that is not sealed");
        }
        return part.isRecord() || part.isEnum() ? Optional.empty() : Optional.of("a class that is neither a record nor an enum");
    }

    private static String unfollowedPartOf(Method answer, Class<?> part, String why) {
        return answer.getDeclaringClass().getSimpleName() + "." + answer.getName() + " answers " + answer.getGenericReturnType().getTypeName()
                + ", which reaches " + part.getName() + ", " + why;
    }
}
