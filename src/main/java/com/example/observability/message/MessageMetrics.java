package com.example.observability.message;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
public class MessageMetrics {
    private final MessageRepository repository;
    private final AtomicLong currentMessages = new AtomicLong();
    private final Counter createdMessages;
    private final Counter deletedMessages;

    public MessageMetrics(MessageRepository repository, MeterRegistry registry) {
        this.repository = repository;
        this.createdMessages = registry.counter("app.messages.created");
        this.deletedMessages = registry.counter("app.messages.deleted");
        registry.gauge("app.messages.current", currentMessages);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadCurrentCount() {
        currentMessages.set(repository.count());
    }

    public void messageCreated() {
        createdMessages.increment();
        currentMessages.incrementAndGet();
    }

    public void messageDeleted() {
        deletedMessages.increment();
        currentMessages.updateAndGet(value -> Math.max(0, value - 1));
    }
}
