package io.github.ythibos.edi.architecture;

import java.lang.reflect.Method;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import io.github.ythibos.edi.web.AnsweredTypes;

public final class AnswerWithAnOpenInterface extends ArchCondition<JavaClass> {

    public AnswerWithAnOpenInterface() {
        super("answer a call with a type that reaches an interface that is not sealed");
    }

    @Override
    public void check(JavaClass controller, ConditionEvents events) {
        for (Method answer : AnsweredTypes.answersOf(controller.reflect())) {
            AnsweredTypes.reachedFrom(answer.getGenericReturnType()).stream()
                    .filter(AnswerWithAnOpenInterface::isAnOpenInterface)
                    .forEach(open -> events.add(SimpleConditionEvent.satisfied(controller, openInterfaceOf(answer, open))));
        }
    }

    private static boolean isAnOpenInterface(Class<?> type) {
        return type.isInterface() && !type.isSealed();
    }

    private static String openInterfaceOf(Method answer, Class<?> open) {
        return answer.getDeclaringClass().getSimpleName() + "." + answer.getName() + " answers " + answer.getGenericReturnType().getTypeName()
                + ", which reaches " + open.getName() + ", an interface that is not sealed";
    }
}
