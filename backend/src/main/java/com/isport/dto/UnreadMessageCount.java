package com.isport.dto;

public record UnreadMessageCount(Long eventId, String eventTitle, long unreadCount) {
}
