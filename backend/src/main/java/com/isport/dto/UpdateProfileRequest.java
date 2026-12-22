package com.isport.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
    @NotBlank(message = "Le login est obligatoire")
    @Size(max = 50, message = "Le login ne doit pas dépasser 50 caractères")
    String login,

    @NotBlank(message = "L'email est obligatoire")
    @Email(message = "L'email n'est pas valide")
    @Size(max = 255, message = "L'email ne doit pas dépasser 255 caractères")
    String email
) {}
