package io.xcout.agent.scanner;

import io.xcout.agent.model.ServiceMetadata.EndpointInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads all registered @RequestMapping / @GetMapping / @PostMapping etc. from Spring MVC.
 * Spring MVC already maintains this index — we just drain it.
 */
public class EndpointScanner {

    private static final Logger log = LoggerFactory.getLogger(EndpointScanner.class);

    private final RequestMappingHandlerMapping handlerMapping;

    public EndpointScanner(RequestMappingHandlerMapping handlerMapping) {
        this.handlerMapping = handlerMapping;
    }

    public List<EndpointInfo> scan() {
        Map<RequestMappingInfo, HandlerMethod> methods = handlerMapping.getHandlerMethods();
        List<EndpointInfo> endpoints = new ArrayList<>(methods.size());

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : methods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handler = entry.getValue();

            Set<String> patterns = info.getPatternValues();
            Set<String> httpMethods = methodNames(info);
            String handlerClass = handler.getBeanType().getSimpleName();
            String handlerMethod = handler.getMethod().getName();

            for (String pattern : patterns) {
                if (isInternalSpringEndpoint(pattern)) continue;
                for (String method : httpMethods) {
                    endpoints.add(new EndpointInfo(method, pattern, handlerClass, handlerMethod));
                }
            }
        }

        log.info("[xcout-agent] Scanned {} endpoints", endpoints.size());
        return endpoints;
    }

    private Set<String> methodNames(RequestMappingInfo info) {
        var condition = info.getMethodsCondition();
        if (condition.getMethods().isEmpty()) return Set.of("ANY");
        return condition.getMethods().stream()
                .map(Enum::name)
                .collect(java.util.stream.Collectors.toSet());
    }

    private boolean isInternalSpringEndpoint(String pattern) {
        return pattern.startsWith("/actuator") || pattern.startsWith("/error");
    }

    public static class NoOp extends EndpointScanner {
        public NoOp() { super(null); }
        @Override public List<EndpointInfo> scan() { return List.of(); }
    }
}
