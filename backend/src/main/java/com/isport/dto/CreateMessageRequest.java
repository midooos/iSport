package com.isport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Corps de POST /api/events/{id}/messages (voir docs/api-contract.md)
public record CreateMessageRequest(

    @NotBlank(message = "Le message est vide")
    @Size(max = 500, message = "Le message ne doit pas dépasser 500 caractères")
    String content) {
}
