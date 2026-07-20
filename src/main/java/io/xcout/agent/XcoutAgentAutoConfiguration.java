package io.xcout.agent;

import io.xcout.agent.config.XcoutAgentProperties;
import io.xcout.agent.interceptor.RestTemplateBeanPostProcessor;
import io.xcout.agent.interceptor.RuntimeCallRegistry;
import io.xcout.agent.interceptor.WebClientBeanPostProcessor;
import io.xcout.agent.publisher.MetadataPublisher;
import io.xcout.agent.scanner.ConfigPropertyScanner;
import io.xcout.agent.scanner.DatabaseScanner;
import io.xcout.agent.scanner.EndpointScanner;
import io.xcout.agent.scanner.DocFileReader;
import io.xcout.agent.scanner.FeignClientScanner;
import io.xcout.agent.scanner.KafkaScanner;
import io.xcout.agent.scanner.RestTemplateScanner;
import io.xcout.agent.watcher.ConfigFileWatcher;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Wires all xcout-agent components: static scanners, runtime interceptors, publisher, and file watcher.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "xcout.agent", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(XcoutAgentProperties.class)
public class XcoutAgentAutoConfiguration {

    // ── Config scanner (always present) ──────────────────────────────────────

    @Bean
    @ConditionalOnMissingBean
    public ConfigPropertyScanner configPropertyScanner(Environment env) {
        return new ConfigPropertyScanner(env);
    }

    // ── Static scanners (conditional on framework presence) ──────────────────

    @Bean
    @ConditionalOnClass(name = "org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping")
    @ConditionalOnBean(RequestMappingHandlerMapping.class)
    @ConditionalOnMissingBean
    public EndpointScanner endpointScanner(RequestMappingHandlerMapping handlerMapping) {
        return new EndpointScanner(handlerMapping);
    }

    @Bean
    @ConditionalOnClass(name = "org.springframework.kafka.config.KafkaListenerEndpointRegistry")
    @ConditionalOnBean(KafkaListenerEndpointRegistry.class)
    @ConditionalOnMissingBean
    public KafkaScanner kafkaScanner(KafkaListenerEndpointRegistry registry) {
        return new KafkaScanner(registry);
    }

    @Bean
    @ConditionalOnClass(name = "jakarta.persistence.EntityManagerFactory")
    @ConditionalOnBean(EntityManagerFactory.class)
    @ConditionalOnMissingBean
    public DatabaseScanner databaseScanner(EntityManagerFactory emf) {
        return new DatabaseScanner(emf);
    }

    @Bean
    @ConditionalOnMissingBean
    public FeignClientScanner feignClientScanner(ApplicationContext ctx) {
        return new FeignClientScanner(ctx);
    }

    @Bean
    @ConditionalOnMissingBean
    public RestTemplateScanner restTemplateScanner(ApplicationContext ctx, XcoutAgentProperties props) {
        return new RestTemplateScanner(ctx, props.getStaticPathPatterns());
    }

    @Bean
    @ConditionalOnMissingBean
    public DocFileReader docFileReader(XcoutAgentProperties props) {
        return new DocFileReader(props);
    }

    // ── Runtime interceptors ──────────────────────────────────────────────────

    @Bean
    @ConditionalOnMissingBean
    public RuntimeCallRegistry runtimeCallRegistry() {
        return new RuntimeCallRegistry();
    }

    @Bean
    @ConditionalOnProperty(prefix = "xcout.agent", name = "capture-runtime-calls", havingValue = "true")
    @ConditionalOnMissingBean
    public RestTemplateBeanPostProcessor restTemplateBeanPostProcessor(RuntimeCallRegistry registry) {
        return new RestTemplateBeanPostProcessor(registry);
    }

    @Bean
    @ConditionalOnProperty(prefix = "xcout.agent", name = "capture-runtime-calls", havingValue = "true")
    @ConditionalOnClass(name = "org.springframework.web.reactive.function.client.WebClient")
    @ConditionalOnMissingBean
    public WebClientBeanPostProcessor webClientBeanPostProcessor(RuntimeCallRegistry registry) {
        return new WebClientBeanPostProcessor(registry);
    }

    // ── Publisher ─────────────────────────────────────────────────────────────

    @Bean
    @ConditionalOnMissingBean
    public MetadataPublisher metadataPublisher(
            XcoutAgentProperties props,
            Environment env,
            ConfigPropertyScanner configScanner,
            DocFileReader docFileReader,
            @Autowired(required = false) EndpointScanner endpointScanner,
            @Autowired(required = false) KafkaScanner kafkaScanner,
            @Autowired(required = false) DatabaseScanner dbScanner,
            FeignClientScanner feignScanner,
            RestTemplateScanner restTemplateScanner,
            RuntimeCallRegistry runtimeRegistry
    ) {
        return new MetadataPublisher(
                props, env, configScanner, docFileReader,
                endpointScanner != null ? endpointScanner : new EndpointScanner.NoOp(),
                kafkaScanner    != null ? kafkaScanner    : new KafkaScanner.NoOp(),
                dbScanner       != null ? dbScanner       : new DatabaseScanner.NoOp(),
                feignScanner,
                restTemplateScanner,
                runtimeRegistry
        );
    }

    // ── File watcher (re-publishes on config change) ──────────────────────────

    @Bean
    @ConditionalOnMissingBean
    public ConfigFileWatcher configFileWatcher(MetadataPublisher publisher) {
        return new ConfigFileWatcher(publisher);
    }
}
