package com.isport.controller;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.CreateMessageRequest;
import com.isport.dto.MessageResponse;
import com.isport.service.EventMessageService;

@RestController
@RequestMapping("/api/events/{id}/messages")
public class EventMessageController {

    private final EventMessageService messages;

    public EventMessageController(EventMessageService messages) {
        this.messages = messages;
    }

    @GetMapping
    public List<MessageResponse> list(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        return messages.findByEvent(id, userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse post(@PathVariable Long id, @AuthenticationPrincipal Long userId,
                                @Valid @RequestBody CreateMessageRequest request) {
        return messages.post(id, request, userId);
    }
}
