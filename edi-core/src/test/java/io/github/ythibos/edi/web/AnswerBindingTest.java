package io.github.ythibos.edi.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.aot.generate.ClassNameGenerator;
import org.springframework.aot.generate.DefaultGenerationContext;
import org.springframework.aot.generate.GenerationContext;
import org.springframework.aot.generate.InMemoryGeneratedFiles;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.ReflectionHintsPredicates;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.beans.factory.aot.BeanRegistrationAotContribution;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RegisteredBean;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.javapoet.ClassName;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.domain.tracker.TicketSettlement;
import io.github.ythibos.edi.domain.validation.NoValidationYet;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
import io.github.ythibos.edi.domain.validation.Validation;

class AnswerBindingTest {

    private static final String EDI_PACKAGES = "io.github.ythibos.edi";
    private static final ReflectionHintsPredicates REFLECTION = RuntimeHintsPredicates.reflection();

    private static RuntimeHints hints;

    @BeforeAll
    static void bindTheAnswersOfEveryController() {
        hints = new RuntimeHints();
        GenerationContext generation = new DefaultGenerationContext(new ClassNameGenerator(ClassName.get(AnswerBindingTest.class)),
                new InMemoryGeneratedFiles(), hints);
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        for (BeanDefinition controller : controllers()) {
            beans.registerBeanDefinition(controller.getBeanClassName(), new RootBeanDefinition(classOf(controller)));
            contributionFor(RegisteredBean.of(beans, controller.getBeanClassName())).applyTo(generation, null);
        }
    }

    @Test
    void bindsTheRecordComponentsOfEveryKindOfRunOfRecord() {
        assertThat(RunOfRecord.class.getPermittedSubclasses()).containsExactlyInAnyOrder(PipelineRun.class, Validation.class, NoValidationYet.class);
        assertBound(PipelineRun.class);
        assertBound(Validation.class);
        assertBound(NoValidationYet.class);
    }

    @Test
    void bindsEveryConfirmationTheCoreCanAnswer() {
        assertThat(Confirmation.class.getPermittedSubclasses()).isNotEmpty().allSatisfy(AnswerBindingTest::assertBound);
    }

    @Test
    void bindsEveryCaseOfASealedPartOfAConfirmation() {
        assertThat(TicketSettlement.class.getPermittedSubclasses()).isNotEmpty().allSatisfy(AnswerBindingTest::assertBound);
    }

    @Test
    void bindsNothingForABeanThatAnswersNoCall() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerBeanDefinition("confirmationText", new RootBeanDefinition(ConfirmationText.class));

        assertThat(new AnswerBinding().processAheadOfTime(RegisteredBean.of(beans, "confirmationText"))).isNull();
    }

    private static List<BeanDefinition> controllers() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        return List.copyOf(scanner.findCandidateComponents(EDI_PACKAGES));
    }

    private static Class<?> classOf(BeanDefinition controller) {
        return ClassUtils.resolveClassName(Objects.requireNonNull(controller.getBeanClassName()), AnswerBindingTest.class.getClassLoader());
    }

    private static BeanRegistrationAotContribution contributionFor(RegisteredBean controller) {
        return Objects.requireNonNull(new AnswerBinding().processAheadOfTime(controller), controller.getBeanName());
    }

    private static void assertBound(Class<?> record) {
        assertThat(REFLECTION.onType(record)).as(record.getName()).accepts(hints);
        for (RecordComponent component : record.getRecordComponents()) {
            assertThat(REFLECTION.onMethodInvocation(component.getAccessor())).as(component.getAccessor().toString()).accepts(hints);
        }
    }
}
