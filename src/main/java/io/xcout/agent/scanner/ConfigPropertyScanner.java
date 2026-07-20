package io.xcout.agent.scanner;

import io.xcout.agent.model.ServiceMetadata.KafkaTopicInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.AbstractEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads the already-loaded Spring Environment (application.properties / application.yml /
 * environment variables) and extracts two things without touching any live beans:
 *
 *   1. Outbound service URLs — values that look like http://payment-service:8080
 *      These become "unresolved outbound URLs" on the dashboard until the user
 *      maps them to a known service name.
 *
 *   2. Kafka topic names — values from keys containing "topic/kafka/event"
 *      that aren't already known consumer topics.
 *
 * No runtime interception. No bytecode tricks. Runs once at startup and again
 * whenever the config file changes (see ConfigFileWatcher).
 */
public class ConfigPropertyScanner {

    private static final Logger log = LoggerFactory.getLogger(ConfigPropertyScanner.class);

    // Property source names that are Spring internals — skip them
    private static final Set<String> SKIP_SOURCE_PREFIXES = Set.of(
            "systemProperties", "systemEnvironment", "servletContextInitParams",
            "servletConfigInitParams", "configurationProperties", "Management"
    );

    private final Environment env;

    public ConfigPropertyScanner(Environment env) {
        this.env = env;
    }

    public ScanResult scan() {
        List<String> outboundUrls = new ArrayList<>();
        List<KafkaTopicInfo> kafkaTopics = new ArrayList<>();
        Set<String> seenUrls = new HashSet<>();
        Set<String> seenTopics = new HashSet<>();

        if (!(env instanceof AbstractEnvironment ae)) {
            log.debug("[xcout-agent] ConfigPropertyScanner: environment is not AbstractEnvironment, skipping");
            return new ScanResult(List.of(), List.of());
        }

        for (PropertySource<?> ps : ae.getPropertySources()) {
            if (shouldSkipSource(ps)) continue;
            if (!(ps instanceof EnumerablePropertySource<?> eps)) continue;

            for (String key : eps.getPropertyNames()) {
                String value = safeResolve(key);
                if (value == null || value.isBlank() || value.length() > 500) continue;

                if (looksLikeServiceUrl(value) && seenUrls.add(normalizeUrl(value))) {
                    outboundUrls.add(normalizeUrl(value));
                } else if (looksLikeKafkaTopic(key, value) && seenTopics.add(value)) {
                    kafkaTopics.add(new KafkaTopicInfo(value, null));
                }
            }
        }

        log.info("[xcout-agent] Config scan: {} outbound URLs, {} Kafka topics",
                outboundUrls.size(), kafkaTopics.size());
        return new ScanResult(List.copyOf(outboundUrls), List.copyOf(kafkaTopics));
    }

    // ── Detection heuristics ──────────────────────────────────────────────────

    private boolean looksLikeServiceUrl(String value) {
        if (value.startsWith("http://") || value.startsWith("https://")) return true;
        // hostname:port — e.g.  payment-service:8080  or  10.0.0.5:8443
        return value.matches("[a-zA-Z][a-zA-Z0-9._-]{1,62}:[1-9][0-9]{1,4}(/.*)?");
    }

    /**
     * A property is treated as a Kafka topic name when:
     *  - the key contains a topic/kafka/event hint, AND
     *  - the value is a valid Kafka topic name (letters, digits, dots, dashes, underscores)
     *  - the value isn't a URL, a number, a boolean, or obviously a class name
     */
    private boolean looksLikeKafkaTopic(String key, String value) {
        String k = key.toLowerCase();
        boolean keyHint = k.contains("topic") || k.contains("kafka.event")
                || k.contains("kafka.channel") || k.contains("kafka.produce")
                || k.contains("kafka.consumer") || k.contains("kafka.input")
                || k.contains("kafka.output") || k.equals("spring.kafka.template.default-topic");

        boolean validTopicName = value.matches("[a-zA-Z0-9._-]{2,249}")
                && !value.contains("//")
                && !value.startsWith("http")
                && !value.matches("\\d+")
                && !value.equalsIgnoreCase("true")
                && !value.equalsIgnoreCase("false")
                && !value.contains(".");  // dots → usually a class name or hostname

        // also accept dotted topic names only when key is very specific about being a topic
        boolean dottedTopicOk = k.contains("topic") && value.matches("[a-zA-Z0-9][a-zA-Z0-9._-]{1,248}");

        return keyHint && (validTopicName || dottedTopicOk);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private boolean shouldSkipSource(PropertySource<?> ps) {
        String name = ps.getName();
        return SKIP_SOURCE_PREFIXES.stream().anyMatch(name::startsWith);
    }

    private String safeResolve(String key) {
        try {
            return env.getProperty(key);
        } catch (Exception e) {
            return null; // unresolvable placeholder like ${some.missing.key}
        }
    }

    /** Strip path and trailing slash so http://svc:8080/api/v1 → http://svc:8080 */
    private String normalizeUrl(String value) {
        if (!value.startsWith("http")) return value;
        try {
            URI uri = new URI(value);
            int port = uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + (port != -1 ? ":" + port : "");
        } catch (Exception e) {
            return value;
        }
    }

    // ── Result ────────────────────────────────────────────────────────────────

    public record ScanResult(List<String> outboundUrls, List<KafkaTopicInfo> kafkaTopics) {}
}
