package com.foodhub.payment.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    public static final String TOPIC_PAYMENT_INITIATED = "payment.initiated";
    public static final String TOPIC_PAYMENT_SUCCEEDED = "payment.succeeded";
    public static final String TOPIC_PAYMENT_FAILED = "payment.failed";
    public static final String TOPIC_PAYMENT_REFUNDED = "payment.refunded";
    public static final String TOPIC_PAYMENT_CANCELLED = "payment.cancelled";
    public static final String TOPIC_ORDER_CANCELLED = "order.cancelled";

    @Bean
    public NewTopic paymentInitiatedTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_INITIATED).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic paymentSucceededTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_SUCCEEDED).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic paymentFailedTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_FAILED).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic paymentRefundedTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_REFUNDED).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic paymentCancelledTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_CANCELLED).partitions(3).replicas(1).build();
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(2000L, 3L));
    }
}
