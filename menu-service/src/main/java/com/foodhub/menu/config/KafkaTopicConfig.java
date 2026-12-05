package com.foodhub.menu.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    public static final String TOPIC_MENU_ITEM_CREATED = "menu.item.created";
    public static final String TOPIC_MENU_ITEM_UPDATED = "menu.item.updated";
    public static final String TOPIC_MENU_ITEM_AVAILABILITY_CHANGED = "menu.item.availability-changed";
    public static final String TOPIC_MENU_ITEM_DELETED = "menu.item.deleted";

    @Bean
    public NewTopic menuItemCreatedTopic() {
        return TopicBuilder.name(TOPIC_MENU_ITEM_CREATED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic menuItemUpdatedTopic() {
        return TopicBuilder.name(TOPIC_MENU_ITEM_UPDATED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic menuItemAvailabilityChangedTopic() {
        return TopicBuilder.name(TOPIC_MENU_ITEM_AVAILABILITY_CHANGED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic menuItemDeletedTopic() {
        return TopicBuilder.name(TOPIC_MENU_ITEM_DELETED)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
