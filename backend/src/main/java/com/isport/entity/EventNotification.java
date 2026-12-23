package com.isport.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "event_notifications", indexes = {
    @Index(name = "idx_event_notifications_user", columnList = "user_id, created_at")
})
public class EventNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "event_id", nullable = false) private Long eventId; @Column(name = "event_title", nullable = false, length = 120) private String eventTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventNotificationType type;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    protected EventNotification() {
        // requis par JPA
    }

    public EventNotification(User user, Event event, EventNotificationType type, String message,
                             LocalDateTime createdAt) {
        this.user = user;
        this.eventId = event.getId(); this.eventTitle = event.getTitle();
        this.type = type;
        this.message = message;
        this.createdAt = createdAt;
    }

    public void markRead(LocalDateTime when) {
        if (readAt == null) {
            readAt = when;
        }
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public Long getEventId() { return eventId; } public String getEventTitle() { return eventTitle; }
    public EventNotificationType getType() { return type; }
    public String getMessage() { return message; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReadAt() { return readAt; }
}
