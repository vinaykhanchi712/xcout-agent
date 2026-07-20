package io.xcout.agent.publisher;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.xcout.agent.config.XcoutAgentProperties;
import io.xcout.agent.model.ServiceMetadata;
import io.xcout.agent.scanner.ConfigPropertyScanner;
import io.xcout.agent.scanner.DatabaseScanner;
import io.xcout.agent.scanner.DocFileReader;
import io.xcout.agent.scanner.EndpointScanner;
import io.xcout.agent.scanner.FeignClientScanner;
import io.xcout.agent.scanner.KafkaScanner;
import io.xcout.agent.interceptor.RuntimeCallRegistry;
import io.xcout.agent.scanner.RestTemplateScanner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Publishes ServiceMetadata to xcout-server on startup and on a configurable interval.
 * Combines offline scan data (config, annotations, JPA) with runtime-observed URLs
 * from RestTemplate / WebClient interceptors.
 *
 * publishNow() is also called directly by ConfigFileWatcher on config file changes.
 */
public class MetadataPublisher implements ApplicationListener<ApplicationReadyEvent>, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(MetadataPublisher.class);

    private final XcoutAgentProperties props;
    private final Environment env;
    private final ConfigPropertyScanner configScanner;
    private final DocFileReader docFileReader;
    private final EndpointScanner endpointScanner;
    private final KafkaScanner kafkaScanner;
    private final DatabaseScanner dbScanner;
    private final FeignClientScanner feignScanner;
    private final RestTemplateScanner restTemplateScanner;
    private final RuntimeCallRegistry runtimeRegistry;

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            r -> new Thread(r, "xcout-republish"));

    public MetadataPublisher(
            XcoutAgentProperties props,
            Environment env,
            ConfigPropertyScanner configScanner,
            DocFileReader docFileReader,
            EndpointScanner endpointScanner,
            KafkaScanner kafkaScanner,
            DatabaseScanner dbScanner,
            FeignClientScanner feignScanner,
            RestTemplateScanner restTemplateScanner,
            RuntimeCallRegistry runtimeRegistry) {
        this.props = props;
        this.env = env;
        this.configScanner = configScanner;
        this.docFileReader = docFileReader;
        this.endpointScanner = endpointScanner;
        this.kafkaScanner = kafkaScanner;
        this.dbScanner = dbScanner;
        this.feignScanner = feignScanner;
        this.restTemplateScanner = restTemplateScanner;
        this.runtimeRegistry = runtimeRegistry;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        publishNow();
        int interval = props.getRepublishIntervalSeconds();
        if (interval > 0) {
            scheduler.scheduleAtFixedRate(this::publishNow, interval, interval, TimeUnit.SECONDS);
            log.info("[xcout-agent] Scheduled republish every {}s to capture runtime-observed URLs", interval);
        }
    }

    @Override
    public void destroy() {
        scheduler.shutdownNow();
    }

    /** Called on startup, by ConfigFileWatcher on config changes, and on each scheduled interval. */
    public void publishNow() {
        String serverUrl = props.getServerUrl();
        if (serverUrl == null || serverUrl.isBlank()) {
            log.warn("[xcout-agent] xcout.agent.server-url not set — metadata not published");
            return;
        }

        ServiceMetadata metadata = buildMetadata();
        try {
            String json = mapper.writeValueAsString(metadata);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(serverUrl + "/api/internal/register"))
                    .header("Content-Type", "application/json")
                    .header("X-Xcout-Org-Token", props.getOrgToken() != null ? props.getOrgToken() : "")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .timeout(Duration.ofSeconds(10))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("[xcout-agent] Published '{}' — {} endpoints, {} unresolved URLs, {} runtime URLs, {} kafka consumers",
                        metadata.serviceName(),
                        metadata.endpoints().size(),
                        metadata.unresolvedOutboundUrls().size(),
                        metadata.runtimeObservedUrls().size(),
                        metadata.kafkaConsumes().size());
            } else {
                log.warn("[xcout-agent] xcout-server responded {}: {}", response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.warn("[xcout-agent] Failed to publish to xcout-server ({}): {}", serverUrl, e.getMessage());
        }
    }

    // ── Build ─────────────────────────────────────────────────────────────────

    private ServiceMetadata buildMetadata() {
        ConfigPropertyScanner.ScanResult config = configScanner.scan();

        List<ServiceMetadata.EndpointInfo>         endpoints          = safeCall(endpointScanner::scan,           List.of());
        List<ServiceMetadata.KafkaTopicInfo>       kafkaConsumes      = safeCall(kafkaScanner::scanConsumers,    List.of());
        List<ServiceMetadata.DatabaseInfo>         databases          = safeCall(dbScanner::scan,                List.of());
        List<ServiceMetadata.HttpOutboundCall>     feignCalls         = safeCall(feignScanner::scan,             List.of());
        List<ServiceMetadata.RestTemplateCallInfo> restTemplateCalls  = safeCall(restTemplateScanner::scan,      List.of());

        // Config-detected topics that are NOT already registered as @KafkaListener consumers
        // are treated as produced topics (best-effort heuristic)
        List<ServiceMetadata.KafkaTopicInfo> kafkaProduces = config.kafkaTopics().stream()
                .filter(t -> kafkaConsumes.stream().noneMatch(c -> c.topic().equals(t.topic())))
                .toList();

        DocFileReader.DocResult doc = docFileReader.read();
        return new ServiceMetadata(
                resolveServiceName(),
                resolveVersion(),
                resolveHost(),
                env.getProperty("server.port", Integer.class, 8080),
                props.getOrgToken(),
                Instant.now(),
                endpoints,
                feignCalls,
                restTemplateCalls,
                config.outboundUrls(),
                runtimeRegistry.getAll(),
                kafkaProduces,
                kafkaConsumes,
                databases,
                doc != null ? doc.content()  : null,
                doc != null ? doc.checksum() : null
        );
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String resolveServiceName() {
        String name = props.getServiceName();
        if (name != null && !name.isBlank()) return name;
        return env.getProperty("spring.application.name", "unknown-service");
    }

    private String resolveVersion() {
        String v = env.getProperty("spring.application.version");
        if (v != null) return v;
        String impl = getClass().getPackage().getImplementationVersion();
        return impl != null ? impl : "unknown";
    }

    private String resolveHost() {
        try { return InetAddress.getLocalHost().getHostName(); }
        catch (Exception e) { return "localhost"; }
    }

    private <T> T safeCall(Callable<T> fn, T fallback) {
        try { return fn.call(); }
        catch (Exception e) {
            log.debug("[xcout-agent] Scanner skipped ({}): {}", fn.getClass().getSimpleName(), e.getMessage());
            return fallback;
        }
    }
}
