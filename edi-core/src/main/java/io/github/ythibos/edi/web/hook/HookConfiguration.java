package io.github.ythibos.edi.web.hook;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class HookConfiguration {

    @Bean
    WebMvcConfigurer workAfterTheHooksAnswer(AfterTheAnswer afterTheAnswer) {
        return new WebMvcConfigurer() {

            @Override
            public void addInterceptors(InterceptorRegistry interceptors) {
                interceptors.addInterceptor(afterTheAnswer).addPathPatterns("/api/hooks/**");
            }
        };
    }
}
