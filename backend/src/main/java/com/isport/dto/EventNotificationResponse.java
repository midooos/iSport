package com.isport.dto;

import java.time.LocalDateTime;

import com.isport.entity.EventNotification;

public record EventNotificationResponse(
    Long id,
    Long eventId,
    String eventTitle,
    String type,
    String message,
    LocalDateTime createdAt,
    boolean read
) {

    public static EventNotificationResponse from(EventNotification notification) {
        return new EventNotificationResponse(
            notification.getId(),
            notification.getEventId(),
            notification.getEventTitle(),
            notification.getType().name(),
            notification.getMessage(),
            notification.getCreatedAt(),
            notification.getReadAt() != null);
    }
}
