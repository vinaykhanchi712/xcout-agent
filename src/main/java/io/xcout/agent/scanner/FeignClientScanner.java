package io.xcout.agent.scanner;

import io.xcout.agent.model.ServiceMetadata.HttpOutboundCall;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Detects @FeignClient beans at startup to capture declared target hosts.
 * Uses reflection so there's no compile-time dependency on spring-cloud-openfeign.
 * Silently skips if OpenFeign is not on the classpath.
 */
public class FeignClientScanner {

    private static final Logger log = LoggerFactory.getLogger(FeignClientScanner.class);
    private static final String FEIGN_CLIENT_CLASS = "org.springframework.cloud.openfeign.FeignClient";

    private final ApplicationContext ctx;

    public FeignClientScanner(ApplicationContext ctx) {
        this.ctx = ctx;
    }

    @SuppressWarnings("unchecked")
    public List<HttpOutboundCall> scan() {
        List<HttpOutboundCall> calls = new ArrayList<>();

        Class<? extends Annotation> feignClientAnnotation;
        try {
            feignClientAnnotation = (Class<? extends Annotation>) Class.forName(FEIGN_CLIENT_CLASS);
        } catch (ClassNotFoundException e) {
            return calls; // OpenFeign not on classpath
        }

        for (String beanName : ctx.getBeanDefinitionNames()) {
            try {
                Object bean = ctx.getBean(beanName);
                Class<?> type = ctx.getType(beanName);
                if (type == null) continue;

                // FeignClient proxies implement the annotated interface
                for (Class<?> iface : type.getInterfaces()) {
                    Annotation ann = iface.getAnnotation(feignClientAnnotation);
                    if (ann == null) continue;

                    String targetHost = extractAttribute(ann, "url");
                    String clientName = extractAttribute(ann, "name");
                    if (targetHost == null || targetHost.isBlank()) {
                        // service-discovery mode: name is the logical service name
                        targetHost = "http://" + clientName;
                    }

                    calls.add(new HttpOutboundCall(targetHost, "FEIGN"));
                }
            } catch (Exception ignored) {
                // bean creation or reflection errors — skip this bean
            }
        }

        log.info("[xcout-agent] Scanned {} Feign client targets", calls.size());
        return calls;
    }

    private String extractAttribute(Annotation ann, String attribute) {
        try {
            Method m = ann.annotationType().getDeclaredMethod(attribute);
            Object value = m.invoke(ann);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
