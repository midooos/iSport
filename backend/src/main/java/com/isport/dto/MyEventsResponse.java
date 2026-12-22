package com.isport.dto;

import java.util.List;

// US-20 : historique des événements de l'utilisateur connecté (GET /api/users/me/events).
// upcoming : à venir, du plus proche au plus lointain
// past     : passés, du plus récent au plus ancien
public record MyEventsResponse(List<EventResponse> upcoming, List<EventResponse> past) {
}
