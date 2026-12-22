package com.isport.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "event_message_reads", uniqueConstraints = {
    @UniqueConstraint(name = "uk_event_message_reads_event_user", columnNames = {"event_id", "user_id"})
})
public class EventMessageRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "last_read_at", nullable = false)
    private LocalDateTime lastReadAt;

    @Column(name = "last_read_message_id")
    private Long lastReadMessageId;

    protected EventMessageRead() {
        // requis par JPA
    }

    public EventMessageRead(Event event, User user, LocalDateTime lastReadAt, Long lastReadMessageId) {
        this.event = event;
        this.user = user;
        this.lastReadAt = lastReadAt;
        this.lastReadMessageId = lastReadMessageId;
    }

    public void markRead(LocalDateTime readAt, Long messageId) {
        this.lastReadAt = readAt;
        this.lastReadMessageId = messageId;
    }

    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public User getUser() { return user; }
    public LocalDateTime getLastReadAt() { return lastReadAt; }
    public Long getLastReadMessageId() { return lastReadMessageId; }
}
