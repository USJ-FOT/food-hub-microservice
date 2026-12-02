package com.foodhub.payment.kafka;

import com.foodhub.payment.event.PaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventProducer {

    private static final long SEND_TIMEOUT_SECONDS = 10L;

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publish(String topic, String key, PaymentEvent event) throws Exception {
        var result = kafkaTemplate.send(topic, key, event)
                .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

        log.info("Published {} to topic '{}' with key '{}' at offset {}",
                event.getEventType(), topic, key, result.getRecordMetadata().offset());
    }
}
