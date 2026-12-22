package com.isport.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.UnreadMessageCount;
import com.isport.service.EventMessageService;

@RestController
@RequestMapping("/api/events/messages/unread")
public class MessageNotificationController {

    private final EventMessageService messages;

    public MessageNotificationController(EventMessageService messages) {
        this.messages = messages;
    }

    @GetMapping
    public List<UnreadMessageCount> unread(@AuthenticationPrincipal Long userId) {
        return messages.findUnreadCounts(userId);
    }
}
