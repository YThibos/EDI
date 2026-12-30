package io.github.ythibos.edi.web;

import java.lang.reflect.Method;

import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.beans.factory.aot.BeanRegistrationAotContribution;
import org.springframework.beans.factory.aot.BeanRegistrationAotProcessor;
import org.springframework.beans.factory.support.RegisteredBean;

final class AnswerBinding implements BeanRegistrationAotProcessor {

    @Override
    public BeanRegistrationAotContribution processAheadOfTime(RegisteredBean bean) {
        Class<?> type = bean.getBeanClass();
        return AnsweredTypes.isAController(type) ? (generation, _) -> bindTheAnswersOf(type, generation.getRuntimeHints()) : null;
    }

    private static void bindTheAnswersOf(Class<?> controller, RuntimeHints hints) {
        new BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(), answeredTypesOf(controller));
    }

    private static Class<?>[] answeredTypesOf(Class<?> controller) {
        return AnsweredTypes.answersOf(controller).stream()
                .map(Method::getGenericReturnType)
                .flatMap(answer -> AnsweredTypes.reachedFrom(answer).stream())
                .distinct()
                .toArray(Class<?>[]::new);
    }
}
