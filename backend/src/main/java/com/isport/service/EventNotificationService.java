package com.isport.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.isport.dto.EventNotificationResponse;
import com.isport.dto.UnreadNotificationCount;
import com.isport.entity.Event;
import com.isport.entity.EventNotification;
import com.isport.entity.EventNotificationType;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.EventNotificationRepository;

@Service
public class EventNotificationService {

    private final EventNotificationRepository repository;
    @org.springframework.beans.factory.annotation.Autowired private com.isport.community.Community community;

    public EventNotificationService(EventNotificationRepository repository) {
        this.repository = repository;
    }

    // US-14 : chaque inscrit est prévenu, sauf l'organisateur qui a fait la modification
    @Transactional
    public void notifyParticipants(Event event, EventNotificationType type, String message) {
        Long organizerId = event.getOrganizer() == null ? null : event.getOrganizer().getId();
        LocalDateTime now = LocalDateTime.now();
        for (User participant : event.getParticipants()) {
            if (participant.getId().equals(organizerId)) {
                continue;
            }
            if (!community.settings(participant.getId()).updates()) continue;
            repository.save(new EventNotification(participant, event, type, message, now));
        }
    }

    @Transactional(readOnly = true)
    public List<EventNotificationResponse> findAll(Long userId) {
        return repository.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
            .map(EventNotificationResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public UnreadNotificationCount unreadCount(Long userId) {
        return new UnreadNotificationCount(repository.countByUserIdAndReadAtIsNull(userId));
    }

    @Transactional
    public EventNotificationResponse markRead(Long id, Long userId) {
        EventNotification notification = repository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification introuvable"));
        notification.markRead(LocalDateTime.now());
        return EventNotificationResponse.from(notification);
    }

    @Transactional
    public void markAllRead(Long userId) {
        repository.markAllRead(userId, LocalDateTime.now());
    }
}
