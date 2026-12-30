package io.github.ythibos.edi.web;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

public final class AnsweredTypes {

    private static final String EDI_PACKAGES = "io.github.ythibos.edi";

    private AnsweredTypes() {
    }

    public static boolean isAController(Class<?> type) {
        return MergedAnnotations.from(type).isPresent(RestController.class);
    }

    public static List<Method> answersOf(Class<?> controller) {
        return Arrays.stream(controller.getDeclaredMethods()).filter(AnsweredTypes::answersACall).toList();
    }

    public static Set<Class<?>> reachedFrom(Type answer) {
        Set<Class<?>> reached = new LinkedHashSet<>();
        reach(answer, reached);
        return reached;
    }

    private static boolean answersACall(Method method) {
        return MergedAnnotations.from(method).isPresent(RequestMapping.class);
    }

    private static void reach(Type type, Set<Class<?>> reached) {
        switch (type) {
            case ParameterizedType parameterized -> {
                reach(parameterized.getRawType(), reached);
                for (Type argument : parameterized.getActualTypeArguments()) {
                    reach(argument, reached);
                }
            }
            case Class<?> array when array.isArray() -> reach(array.getComponentType(), reached);
            case Class<?> plain when isEdis(plain) -> reachOnce(plain, reached);
            default -> {
            }
        }
    }

    private static boolean isEdis(Class<?> type) {
        return type.getPackageName().startsWith(EDI_PACKAGES);
    }

    private static void reachOnce(Class<?> type, Set<Class<?>> reached) {
        if (!reached.add(type)) {
            return;
        }
        if (type.isSealed()) {
            for (Class<?> permitted : type.getPermittedSubclasses()) {
                reach(permitted, reached);
            }
        }
        if (type.isRecord()) {
            for (RecordComponent component : type.getRecordComponents()) {
                reach(component.getGenericType(), reached);
            }
        }
    }
}
