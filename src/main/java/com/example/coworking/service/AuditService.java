package com.example.coworking.service;

import com.example.coworking.model.AuditEvent;
import com.example.coworking.repository.AuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditEventRepository repository;
    private final Clock clock;

    public void record(Long actorId, String action, Long entityId) {
        AuditEvent event = new AuditEvent();
        event.setActorId(actorId);
        event.setAction(action);
        event.setEntityId(entityId);
        event.setCreatedAt(clock.instant());
        repository.save(event);
    }

    public List<Entry> latest() {
        return repository.findAll(PageRequest.of(0, 100, Sort.by("id").descending())).stream()
                .map(event -> new Entry(event.getActorId(), event.getAction(), event.getEntityId(), event.getCreatedAt()))
                .toList();
    }

    public record Entry(Long actorId, String action, Long entityId, Instant createdAt) {}
}
