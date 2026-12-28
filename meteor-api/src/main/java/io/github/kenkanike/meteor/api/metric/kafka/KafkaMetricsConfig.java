package io.github.kenkanike.meteor.api.metric.kafka;

import io.github.kenkanike.meteor.core.metrics.RunMetricsBatch;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Kafka setup for the local and Kubernetes stacks. Nothing here loads on the hosted service.
 */
@Configuration
@ConditionalOnBooleanProperty("meteor.metrics.kafka.enabled")
public class KafkaMetricsConfig {

    /**
     * The metrics topic. Six partitions let several api instances share the load; batches for one run stay on one
     * partition because the run id is the key.
     *
     * @return topic definition
     */
    @Bean
    NewTopic runMetricsTopic() {
        return TopicBuilder.name(RunMetricsBatch.TOPIC).partitions(6).replicas(1).build();
    }

    @Bean
    KafkaMetricsListener kafkaMetricsListener(io.github.kenkanike.meteor.api.metric.MetricService metrics) {
        return new KafkaMetricsListener(metrics);
    }
}
