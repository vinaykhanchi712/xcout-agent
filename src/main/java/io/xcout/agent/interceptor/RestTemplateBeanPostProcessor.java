package io.xcout.agent.interceptor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.web.client.RestTemplate;

/**
 * Automatically adds RestTemplateInterceptor to every RestTemplate bean in the context.
 * Runs as a BeanPostProcessor so all RestTemplate beans — including those declared by
 * third-party auto-configurations — are covered without any manual wiring.
 */
public class RestTemplateBeanPostProcessor implements BeanPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(RestTemplateBeanPostProcessor.class);

    private final RestTemplateInterceptor interceptor;

    public RestTemplateBeanPostProcessor(RuntimeCallRegistry registry) {
        this.interceptor = new RestTemplateInterceptor(registry);
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof RestTemplate rt) {
            // Guard against double-registration if the context is refreshed
            if (!rt.getInterceptors().contains(interceptor)) {
                rt.getInterceptors().add(interceptor);
                log.debug("[xcout-agent] Attached runtime interceptor to RestTemplate bean '{}'", beanName);
            }
        }
        return bean;
    }
}
