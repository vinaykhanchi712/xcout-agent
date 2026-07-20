package io.xcout.agent.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Full picture of one microservice, published to xcout-server on startup and
 * periodically thereafter. Combines offline analysis (config, annotations, JPA
 * metamodel) with runtime-observed outbound URLs captured via HTTP interceptors.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ServiceMetadata(
        String serviceName,
        String serviceVersion,
        String host,
        int port,
        String orgToken,
        Instant capturedAt,

        /** REST endpoints this service exposes (from Spring MVC handler mapping). */
        List<EndpointInfo> endpoints,

        /**
         * HTTP calls to other services where the target is already resolved to a service name.
         * Currently populated by Feign client scanning (@FeignClient annotation).
         */
        List<HttpOutboundCall> httpCalls,

        /**
         * API paths discovered from RestTemplate / WebClient static field constants.
         * Each entry names the calling class and the path segments it defines.
         * The base URL is resolved separately via unresolvedOutboundUrls.
         */
        List<RestTemplateCallInfo> restTemplateCalls,

        /**
         * Raw outbound URLs found in application.properties / application.yml.
         * Example: "http://payment-service:8080", "user-svc:8083"
         *
         * These are shown on the xcout-server dashboard as "needs mapping" until the user
         * assigns them to a known service name. Once mapped, the edge is created in the graph
         * and future registrations with the same URL are auto-resolved.
         */
        List<String> unresolvedOutboundUrls,

        /**
         * Base URLs actually observed in outbound HTTP calls at runtime.
         * Captured by RestTemplate / WebClient interceptors and accumulated across
         * republish cycles. Complements unresolvedOutboundUrls with live evidence.
         */
        List<String> runtimeObservedUrls,

        /**
         * Kafka topics this service produces.
         * Populated from config properties whose keys contain "topic/produce/output" hints.
         */
        List<KafkaTopicInfo> kafkaProduces,

        /** Kafka topics this service consumes (from @KafkaListener registry). */
        List<KafkaTopicInfo> kafkaConsumes,

        /** Database tables owned by this service (from JPA entity metamodel). */
        List<DatabaseInfo> databases,

        /**
         * Contents of xcout-docs.md (or xcout.agent.doc-file) found in the project root.
         * Written by the service owner, ideally generated with Claude.
         * Null/empty if the file doesn't exist — the chatbot still works, just without description context.
         */
        String serviceDoc,

        /**
         * SHA-256 hex of serviceDoc content.
         * The server skips writing the description when this matches the stored checksum,
         * avoiding unnecessary Neo4j writes on re-deployments with unchanged docs.
         */
        String serviceDocChecksum
) {

    public record EndpointInfo(String method, String path, String handlerClass, String handlerMethod) {}

    public record HttpOutboundCall(String targetService, String clientType) {}

    public record RestTemplateCallInfo(String callerClass, List<String> paths) {}

    public record KafkaTopicInfo(String topic, String groupId) {}

    public record DatabaseInfo(String tableName, String entityClass) {}
}
