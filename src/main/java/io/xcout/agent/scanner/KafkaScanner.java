package io.xcout.agent.scanner;

import io.xcout.agent.model.ServiceMetadata.KafkaTopicInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.util.ArrayList;
import java.util.List;

/**
 * Scans Kafka consumers via KafkaListenerEndpointRegistry (which knows every @KafkaListener
 * registered in the application context at startup).
 *
 * Producer topic detection is handled separately via KafkaProducerInterceptor (AOP),
 * which writes into CapturedCallsStore.
 */
public class KafkaScanner {

    private static final Logger log = LoggerFactory.getLogger(KafkaScanner.class);

    private final KafkaListenerEndpointRegistry registry;

    public KafkaScanner(KafkaListenerEndpointRegistry registry) {
        this.registry = registry;
    }

    public List<KafkaTopicInfo> scanConsumers() {
        List<KafkaTopicInfo> consumers = new ArrayList<>();

        for (MessageListenerContainer container : registry.getListenerContainers()) {
            var props = container.getContainerProperties();
            String groupId = props.getGroupId();

            String[] topics = props.getTopics();
            if (topics != null) {
                for (String topic : topics) {
                    consumers.add(new KafkaTopicInfo(topic, groupId));
                }
            }

            // Pattern-based listeners (e.g. @KafkaListener(topicPattern = "orders.*"))
            var pattern = props.getTopicPattern();
            if (pattern != null) {
                consumers.add(new KafkaTopicInfo("pattern:" + pattern.pattern(), groupId));
            }
        }

        log.info("[xcout-agent] Scanned {} Kafka consumer topics", consumers.size());
        return consumers;
    }

    public static class NoOp extends KafkaScanner {
        public NoOp() { super(null); }
        @Override public List<KafkaTopicInfo> scanConsumers() { return List.of(); }
    }
}
