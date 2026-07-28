package com.example.observability.message;

import com.example.observability.event.MessageEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class) // unit
class MessageServiceTest {

    @Mock
    private MessageRepository repository;

    @Mock
    private MessageEventPublisher eventPublisher;

    @Mock
    private MessageMetrics metrics;

    @InjectMocks
    private MessageService service;

    @Test
    void createsTrimmedMessageAndPublishesEvent() {
        Message saved = new Message(1L, "привет", Instant.parse("2026-01-01T00:00:00Z"));

        when(repository.save(org.mockito.ArgumentMatchers.any(Message.class))).thenReturn(saved);

        MessageResponse response = service.create(new MessageRequest("  привет  "));

        ArgumentCaptor<Message> entity = ArgumentCaptor.forClass(Message.class);

        verify(repository).save(entity.capture());

        assertThat(entity.getValue().getText()).isEqualTo("привет");
        assertThat(response.id()).isEqualTo(1L);

        verify(metrics).messageCreated();

        verify(eventPublisher).publish(org.mockito.ArgumentMatchers.argThat(event ->
                event.type().equals("CREATED") && event.messageId().equals(1L)));
    }

    @Test
    void returnsNotFoundForUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L))
                .isInstanceOf(MessageNotFoundException.class)
                .hasMessage("Сообщение с идентификатором 99 не найдено");
    }

    @Test
    void deletesExistingMessage() {
        Message message = new Message(7L, "пока", Instant.parse("2026-01-01T00:00:00Z"));
        when(repository.findById(7L)).thenReturn(Optional.of(message));

        service.delete(7L);

        verify(repository).delete(message);
        verify(metrics).messageDeleted();
        verify(eventPublisher).publish(org.mockito.ArgumentMatchers.argThat(event ->
                event.type().equals("DELETED") && event.messageId().equals(7L)));
    }
}
