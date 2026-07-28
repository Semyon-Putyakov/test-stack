package com.example.observability.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class MessageEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(MessageEventPublisher.class);

    private final KafkaTemplate<String, MessageEvent> kafkaTemplate;
    private final String topic;

    public MessageEventPublisher(KafkaTemplate<String, MessageEvent> kafkaTemplate, @Value("${app.kafka.topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    // отправляет event и данные о нем в кафку
    public void publish(MessageEvent event) {
        try {
            kafkaTemplate
                    .send(topic, String.valueOf(event.messageId()), event) //отправляет event в топик
                    .whenComplete((result, error) //после отправки записывает в лог успех или ошибку
                            -> {
                        if (error == null) {
                            log.info("Событие Kafka отправлено: тип={}, идентификатор сообщения={}", event.type(), event.messageId());
                        } else {
                            log.warn("Не удалось отправить событие Kafka для сообщения с идентификатором={}", event.messageId(), error);
                        }
                    });
        } catch (RuntimeException error) {
            log.warn("Kafka недоступна; событие для сообщения с идентификатором={} пропущено", event.messageId(), error);
        }
    }
}
