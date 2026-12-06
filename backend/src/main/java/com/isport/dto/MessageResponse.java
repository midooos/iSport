package com.isport.dto;

import java.time.temporal.ChronoUnit;

import com.isport.entity.EventMessage;

// Un message d'événement (voir docs/api-contract.md). sentAt s'écrit "2026-12-05T18:04:12".
public record MessageResponse(Long id, String content, String sentAt, Author author) {

    public record Author(Long id, String login) {
    }

    public static MessageResponse from(EventMessage message) {
        return new MessageResponse(
            message.getId(),
            message.getContent(),
            message.getCreatedAt().truncatedTo(ChronoUnit.SECONDS).toString(),
            new Author(message.getAuthor().getId(), message.getAuthor().getLogin()));
    }
}
