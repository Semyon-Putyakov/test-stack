package com.example.observability.event;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MessageEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(MessageEventConsumer.class);

    private final Counter consumedEvents;

    public MessageEventConsumer(MeterRegistry registry) {
        this.consumedEvents = registry.counter("app.kafka.events.consumed");
    }

    //Spring запускает слушателя Kafka и вызывает consume(), когда в указанном топике появляется событие
    @KafkaListener(topics = "${app.kafka.topic}")
    public void consume(MessageEvent event) {
        consumedEvents.increment();
        log.info("Событие Kafka получено: тип={}, идентификатор сообщения={}", event.type(), event.messageId());
    }
}
