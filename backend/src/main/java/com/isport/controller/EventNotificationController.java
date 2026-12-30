package com.isport.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.EventNotificationResponse;
import com.isport.dto.UnreadNotificationCount;
import com.isport.service.EventNotificationService;

// US-14 : notifications de modification ou d'annulation d'un événement
@RestController
@RequestMapping("/api/notifications")
public class EventNotificationController {

    private final EventNotificationService notifications;
    @org.springframework.beans.factory.annotation.Autowired private com.isport.community.Community extra;

    public EventNotificationController(EventNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<EventNotificationResponse> list(@AuthenticationPrincipal Long userId,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="false") boolean community) {
        var items = notifications.findAll(userId);
        if (!community) return items;
        return java.util.stream.Stream.concat(items.stream(), extra.inbox(userId).stream())
            .sorted(java.util.Comparator.comparing(EventNotificationResponse::createdAt).reversed()).toList();
    }

    @GetMapping("/unread-count")
    public UnreadNotificationCount unreadCount(@AuthenticationPrincipal Long userId,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="false") boolean community) {
        var base = notifications.unreadCount(userId);
        return community ? new UnreadNotificationCount(base.unread()+extra.unread(userId)) : base;
    }

    @PostMapping("/{id}/read")
    public EventNotificationResponse markRead(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        return extra.communityId(id) ? extra.read(userId,id) : notifications.markRead(id, userId);
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> markAllRead(@AuthenticationPrincipal Long userId,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="false") boolean community) {
        if (community) extra.readAll(userId);
        notifications.markAllRead(userId);
        return ResponseEntity.noContent().build();
    }
}
