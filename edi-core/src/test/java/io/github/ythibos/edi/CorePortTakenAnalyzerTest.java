package io.github.ythibos.edi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.boot.diagnostics.FailureAnalyzer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.core.io.support.SpringFactoriesLoader.ArgumentResolver;
import org.springframework.core.io.support.SpringFactoriesLoader.FailureHandler;

@Tag("adapter")
class CorePortTakenAnalyzerTest {

    @Test
    void aTakenPortStopsTheCoreWithThePortAndTheSettingThatMovesIt() throws IOException {
        try (ServerSocket holder = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Throwable refused = catchThrowable(() -> startAWebServerOn(holder.getLocalPort()));
            assertThat(refused).isInstanceOf(RuntimeException.class);

            FailureAnalysis analysis = analysedByTheRegisteredAnalyzers(refused);

            assertThat(analysis.getDescription()).isEqualTo("EDI core cannot listen on port " + holder.getLocalPort() + ": another program holds it.");
            assertThat(analysis.getAction()).isEqualTo("Stop the program that holds port " + holder.getLocalPort() + ", or start the core with SERVER_PORT set to a free port.");
        }
    }

    private static FailureAnalysis analysedByTheRegisteredAnalyzers(Throwable failure) {
        return registeredAnalyzers().stream()
                .sorted(AnnotationAwareOrderComparator.INSTANCE)
                .map(analyzer -> analyzer.analyze(failure))
                .filter(Objects::nonNull)
                .findFirst()
                .orElseThrow();
    }

    private static List<FailureAnalyzer> registeredAnalyzers() {
        ArgumentResolver arguments = ArgumentResolver.of(BeanFactory.class, new DefaultListableBeanFactory()).and(Environment.class, new StandardEnvironment());
        FailureHandler skippingAnAnalyzerThatCannotLoad = (factoryType, factoryImplementationName, failure) -> { };
        return SpringFactoriesLoader.forDefaultResourceLocation(CorePortTakenAnalyzerTest.class.getClassLoader())
                .load(FailureAnalyzer.class, arguments, skippingAnAnalyzerThatCannotLoad);
    }

    private static void startAWebServerOn(int port) {
        SpringApplication application = new SpringApplication(AWebServer.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.run("--server.port=" + port).close();
    }

    @Configuration(proxyBeanMethods = false)
    static class AWebServer {

        @Bean
        TomcatServletWebServerFactory webServer(Environment environment) {
            TomcatServletWebServerFactory webServer = new TomcatServletWebServerFactory(environment.getRequiredProperty("server.port", Integer.class));
            webServer.setAddress(InetAddress.getLoopbackAddress());
            return webServer;
        }
    }
}
