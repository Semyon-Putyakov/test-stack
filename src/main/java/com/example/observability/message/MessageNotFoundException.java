package com.example.observability.message;

public class MessageNotFoundException extends RuntimeException {
    public MessageNotFoundException(Long id) {
        super("Сообщение с идентификатором " + id + " не найдено");
    }
}
