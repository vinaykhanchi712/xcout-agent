package io.xcout.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Add to any service's application.properties:
 *
 *   xcout.agent.server-url=http://xcout.internal:8080
 *   xcout.agent.org-token=<key-from-xcout-dashboard>
 *
 * Everything else has sensible defaults.
 */
@ConfigurationProperties(prefix = "xcout.agent")
public class XcoutAgentProperties {

    /** Set to false to disable all scanning/publishing without removing the dependency. */
    private boolean enabled = true;

    /** URL of your self-hosted xcout-server. No trailing slash. */
    private String serverUrl;

    /** Org API token generated in the xcout-server dashboard. */
    private String orgToken;

    /**
     * Override the service name reported to xcout-server.
     * Defaults to ${spring.application.name}.
     */
    private String serviceName;

    /** Seconds to wait after startup before publishing, allowing runtime calls to accumulate. */
    private int publishDelaySeconds = 30;

    /** Republish captured runtime data every N seconds (0 = once only). */
    private int republishIntervalSeconds = 300;

    private boolean captureHttpCalls = true;
    private boolean captureKafkaProducers = true;
    private boolean captureDatabaseTables = true;

    /**
     * Enable runtime interception of RestTemplate and WebClient calls.
     * When true, every outbound HTTP call is recorded and included in the next publish.
     * Defaults to false — must be explicitly opted in because interceptors wrap all
     * RestTemplate beans at startup.
     *
     *   xcout.agent.capture-runtime-calls=true
     */
    private boolean captureRuntimeCalls = false;

    /**
     * Name of the documentation file read from the project working directory.
     * Owners generate this file with Claude and commit it alongside source code.
     * Defaults to "xcout-docs.md" — override with xcout.agent.doc-file=my-docs.md
     */
    private String docFile = "xcout-docs.md";

    /**
     * Prefixes used to identify API path constants during static RestTemplate scanning.
     * A static final String field is treated as an outbound path when its value starts
     * with any entry in this list.
     *
     * Default ["/"] captures all slash-prefixed paths.
     * Narrow it when the codebase has many non-path slash constants, e.g.:
     *
     *   xcout.agent.static-path-patterns=/v1/,/api/,/core/
     */
    private List<String> staticPathPatterns = new java.util.ArrayList<>(List.of("/"));

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getServerUrl() { return serverUrl; }
    public void setServerUrl(String serverUrl) { this.serverUrl = serverUrl; }

    public String getOrgToken() { return orgToken; }
    public void setOrgToken(String orgToken) { this.orgToken = orgToken; }

    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }

    public int getPublishDelaySeconds() { return publishDelaySeconds; }
    public void setPublishDelaySeconds(int publishDelaySeconds) { this.publishDelaySeconds = publishDelaySeconds; }

    public int getRepublishIntervalSeconds() { return republishIntervalSeconds; }
    public void setRepublishIntervalSeconds(int republishIntervalSeconds) { this.republishIntervalSeconds = republishIntervalSeconds; }

    public boolean isCaptureHttpCalls() { return captureHttpCalls; }
    public void setCaptureHttpCalls(boolean captureHttpCalls) { this.captureHttpCalls = captureHttpCalls; }

    public boolean isCaptureKafkaProducers() { return captureKafkaProducers; }
    public void setCaptureKafkaProducers(boolean captureKafkaProducers) { this.captureKafkaProducers = captureKafkaProducers; }

    public boolean isCaptureDatabaseTables() { return captureDatabaseTables; }
    public void setCaptureDatabaseTables(boolean captureDatabaseTables) { this.captureDatabaseTables = captureDatabaseTables; }

    public boolean isCaptureRuntimeCalls() { return captureRuntimeCalls; }
    public void setCaptureRuntimeCalls(boolean captureRuntimeCalls) { this.captureRuntimeCalls = captureRuntimeCalls; }

    public String getDocFile() { return docFile; }
    public void setDocFile(String docFile) { this.docFile = docFile; }

    public List<String> getStaticPathPatterns() { return staticPathPatterns; }
    public void setStaticPathPatterns(List<String> staticPathPatterns) { this.staticPathPatterns = staticPathPatterns; }
}
