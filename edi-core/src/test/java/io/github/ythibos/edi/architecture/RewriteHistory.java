package io.github.ythibos.edi.architecture;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeElement;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.InvokeDynamicInstruction;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

public final class RewriteHistory extends ArchCondition<JavaClass> {

    private static final String PUSH = "push";
    private static final List<String> FORCED_PUSH_WORDS = List.of("--force", "-f", "--force-with-lease", "--force-if-includes", "--mirror");
    private static final String FORCED_REFSPEC = "+";

    public RewriteHistory() {
        super("run a git command that rewrites history");
    }

    @Override
    public void check(JavaClass javaClass, ConditionEvents events) {
        modelOf(javaClass).methods().forEach(method -> rewriteIn(wordsOf(method)).ifPresent(rewrite -> events.add(SimpleConditionEvent.satisfied(
                javaClass, javaClass.getName() + "." + method.methodName().stringValue() + " runs a git command that " + rewrite))));
    }

    public static Optional<String> rewriteIn(Set<String> words) {
        if (words.stream().anyMatch(word -> word.contains("rebase"))) {
            return Optional.of("rebases");
        }
        if (words.stream().anyMatch(word -> word.contains("--amend"))) {
            return Optional.of("amends a commit");
        }
        if (words.contains(PUSH) && words.stream().anyMatch(RewriteHistory::forcesAPush)) {
            return Optional.of("force-pushes");
        }
        return Optional.empty();
    }

    private static boolean forcesAPush(String word) {
        return FORCED_PUSH_WORDS.stream().anyMatch(forced -> word.equals(forced) || word.startsWith(forced + "=")) || word.startsWith(FORCED_REFSPEC);
    }

    private static ClassModel modelOf(JavaClass javaClass) {
        String resource = "/" + javaClass.getName().replace('.', '/') + ".class";
        try (InputStream bytes = RewriteHistory.class.getResourceAsStream(resource)) {
            if (bytes == null) {
                throw new IllegalStateException("The class file of " + javaClass.getName() + " is not on the class path.");
            }
            return ClassFile.of().parse(bytes.readAllBytes());
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static Set<String> wordsOf(MethodModel method) {
        return method.code().stream().flatMap(code -> code.elementStream()).flatMap(RewriteHistory::wordsLoadedBy).collect(Collectors.toSet());
    }

    private static Stream<String> wordsLoadedBy(CodeElement element) {
        return switch (element) {
            case ConstantInstruction.LoadConstantInstruction load when load.constantValue() instanceof String word -> Stream.of(word);
            case InvokeDynamicInstruction dynamic -> dynamic.bootstrapArgs().stream().filter(String.class::isInstance).map(String.class::cast);
            default -> Stream.empty();
        };
    }
}
