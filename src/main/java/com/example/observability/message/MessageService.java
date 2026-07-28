package com.example.observability.message;

import com.example.observability.event.MessageEvent;
import com.example.observability.event.MessageEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MessageService {

    private final MessageRepository repository;
    private final MessageEventPublisher eventPublisher;
    private final MessageMetrics metrics;

    public MessageService(MessageRepository repository, MessageEventPublisher eventPublisher, MessageMetrics metrics) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
        this.metrics = metrics;
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> findAll() {
        return repository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream().map(MessageResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public MessageResponse findById(Long id) {
        return MessageResponse.from(findEntity(id));
    }

    @Transactional
    public MessageResponse create(MessageRequest request) {
        Message saved = repository.save(new Message(request.text().trim()));
        metrics.messageCreated();
        eventPublisher.publish(new MessageEvent("CREATED", saved.getId(), saved.getText()));
        return MessageResponse.from(saved);
    }

    @Transactional
    public void delete(Long id) {
        Message message = findEntity(id);
        repository.delete(message);
        metrics.messageDeleted();
        eventPublisher.publish(new MessageEvent("DELETED", message.getId(), message.getText()));
    }

    private Message findEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> new MessageNotFoundException(id));
    }
}
