package io.xcout.agent.interceptor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Automatically adds an ExchangeFilterFunction to every WebClient bean.
 * Only loaded when spring-webflux is on the classpath
 * (guarded by @ConditionalOnClass in XcoutAgentAutoConfiguration).
 *
 * WebClient is immutable, so postProcessAfterInitialization returns a NEW WebClient
 * instance with the filter prepended. Spring replaces the bean in its registry with
 * this new instance before injecting it into dependent beans.
 */
public class WebClientBeanPostProcessor implements BeanPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(WebClientBeanPostProcessor.class);

    private final ExchangeFilterFunction filter;

    public WebClientBeanPostProcessor(RuntimeCallRegistry registry) {
        this.filter = (request, next) -> {
            registry.record(request.url().toString());
            return next.exchange(request);
        };
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof WebClient wc) {
            log.debug("[xcout-agent] Attached runtime filter to WebClient bean '{}'", beanName);
            return wc.mutate().filter(filter).build();
        }
        return bean;
    }
}
