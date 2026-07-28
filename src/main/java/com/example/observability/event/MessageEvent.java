package com.example.observability.event;

import java.time.Instant;

public record MessageEvent(String type, Long messageId, String text, Instant occurredAt) {

    public MessageEvent(String type, Long messageId, String text) {
        this(type, messageId, text, Instant.now());
    }
}
