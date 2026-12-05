package com.foodhub.fulfilment.config;

import com.foodhub.fulfilment.event.KitchenTicketStatusEventPayload;
import com.foodhub.fulfilment.event.OrderCreatedEventPayload;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.Map;

/**
 * Kafka consumers for order.created and kitchen.ticket.status-changed.
 * Malformed messages are caught by ErrorHandlingDeserializer and skipped;
 * transient failures are retried 3 times, 2s apart, then logged.
 */
@EnableKafka
@Configuration
public class KafkaConsumerConfig {

    @Value("${foodhub.kafka.bootstrap-servers:localhost:9092}")
    private String bootstrapServers;

    @Value("${foodhub.kafka.consumer-group:foodhub-fulfilment-group}")
    private String groupId;

    @Bean
    public ConsumerFactory<String, OrderCreatedEventPayload> orderCreatedConsumerFactory() {
        Map<String, Object> props = baseConsumerProps(OrderCreatedEventPayload.class.getName());
        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, OrderCreatedEventPayload> orderCreatedListenerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, OrderCreatedEventPayload> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(orderCreatedConsumerFactory());
        factory.setCommonErrorHandler(new DefaultErrorHandler(new FixedBackOff(2000L, 3L)));
        return factory;
    }

    @Bean
    public ConsumerFactory<String, KitchenTicketStatusEventPayload> kitchenTicketConsumerFactory() {
        Map<String, Object> props = baseConsumerProps(KitchenTicketStatusEventPayload.class.getName());
        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, KitchenTicketStatusEventPayload> kitchenTicketListenerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, KitchenTicketStatusEventPayload> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(kitchenTicketConsumerFactory());
        factory.setCommonErrorHandler(new DefaultErrorHandler(new FixedBackOff(2000L, 3L)));
        return factory;
    }

    private Map<String, Object> baseConsumerProps(String defaultType) {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        props.put(ErrorHandlingDeserializer.KEY_DESERIALIZER_CLASS, StringDeserializer.class);
        props.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JacksonJsonDeserializer.class);
        // Ignore producer type headers and always map to our own payload class
        props.put(JacksonJsonDeserializer.USE_TYPE_INFO_HEADERS, false);
        props.put(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, defaultType);
        props.put(JacksonJsonDeserializer.TRUSTED_PACKAGES, "com.foodhub.fulfilment.event");
        return props;
    }
}
