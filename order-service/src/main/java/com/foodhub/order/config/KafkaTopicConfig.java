package com.foodhub.order.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    public static final String TOPIC_ORDER_CREATED = "order.created";
    public static final String TOPIC_ORDER_CANCELLED = "order.cancelled";
    public static final String TOPIC_ORDER_CONFIRMED = "order.confirmed";
    public static final String TOPIC_KITCHEN_TICKET_STATUS_CHANGED = "kitchen.ticket.status-changed";
    public static final String TOPIC_FULFILMENT_STATUS_CHANGED = "fulfilment.status-changed";

    @Bean
    public NewTopic orderConfirmedTopic() {
        return TopicBuilder.name(TOPIC_ORDER_CONFIRMED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic orderCreatedTopic() {
        return TopicBuilder.name(TOPIC_ORDER_CREATED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic orderCancelledTopic() {
        return TopicBuilder.name(TOPIC_ORDER_CANCELLED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic kitchenTicketStatusChangedTopic() {
        return TopicBuilder.name(TOPIC_KITCHEN_TICKET_STATUS_CHANGED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic fulfilmentStatusChangedTopic() {
        return TopicBuilder.name(TOPIC_FULFILMENT_STATUS_CHANGED)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
