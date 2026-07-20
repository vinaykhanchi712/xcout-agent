package io.xcout.agent.scanner;

import io.xcout.agent.model.ServiceMetadata.RestTemplateCallInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Finds Spring beans that hold a RestTemplate or WebClient field, then reflects
 * on their static final String constants to extract API path segments.
 *
 * Covers the common Birdeye pattern:
 *   private static final String SOME_API = "/v1/business/biz-lite";
 *   restTemplate.exchange(baseUrl + SOME_API, ...)
 *
 * The base URL itself comes from a config property and is already captured by
 * ConfigPropertyScanner as an unresolved outbound URL. This scanner adds the
 * path-level detail so the dashboard can show which endpoints each service calls.
 */
public class RestTemplateScanner {

    private static final Logger log = LoggerFactory.getLogger(RestTemplateScanner.class);

    private static final Set<String> REST_CLIENT_TYPES = Set.of(
            "org.springframework.web.client.RestTemplate",
            "org.springframework.web.reactive.function.client.WebClient"
    );

    private final ApplicationContext ctx;
    private final Predicate<String> pathMatcher;

    public RestTemplateScanner(ApplicationContext ctx, List<String> staticPathPatterns) {
        this.ctx = ctx;
        // Pre-compile: a value matches if it starts with ANY configured prefix
        this.pathMatcher = staticPathPatterns.isEmpty()
                ? s -> false
                : s -> staticPathPatterns.stream().anyMatch(s::startsWith);
    }

    public List<RestTemplateCallInfo> scan() {
        List<RestTemplateCallInfo> results = new ArrayList<>();
        Set<Class<?>> visited = new HashSet<>();

        for (String beanName : ctx.getBeanDefinitionNames()) {
            try {
                Class<?> type = ctx.getType(beanName);
                if (type == null || !visited.add(type)) continue;

                if (!hasRestClientField(type)) continue;

                List<String> paths = extractPathConstants(type);
                if (!paths.isEmpty()) {
                    results.add(new RestTemplateCallInfo(type.getSimpleName(), paths));
                }
            } catch (Exception ignored) {}
        }

        log.info("[xcout-agent] RestTemplate scan: {} classes with path constants", results.size());
        return results;
    }

    // ── Detection ─────────────────────────────────────────────────────────────

    private boolean hasRestClientField(Class<?> type) {
        Class<?> c = type;
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (REST_CLIENT_TYPES.contains(f.getType().getName())) return true;
            }
            c = c.getSuperclass();
        }
        return false;
    }

    /**
     * Collects static final String fields whose values look like URL paths.
     * Walks the class hierarchy so subclasses that inherit path constants are covered.
     */
    private List<String> extractPathConstants(Class<?> type) {
        List<String> paths = new ArrayList<>();
        Class<?> c = type;
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (!isStaticFinalString(f)) continue;
                try {
                    f.setAccessible(true);
                    Object val = f.get(null);
                    if (val instanceof String s && looksLikePath(s)) {
                        paths.add(s);
                    }
                } catch (Exception ignored) {}
            }
            c = c.getSuperclass();
        }
        return paths;
    }

    private boolean isStaticFinalString(Field f) {
        int mods = f.getModifiers();
        return Modifier.isStatic(mods) && Modifier.isFinal(mods) && f.getType() == String.class;
    }

    private boolean looksLikePath(String s) {
        return s.length() > 1 && !s.contains(" ") && !s.contains("\n") && pathMatcher.test(s);
    }
}
