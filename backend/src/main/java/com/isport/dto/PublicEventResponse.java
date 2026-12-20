package com.isport.dto;

import java.time.LocalDateTime;

public record PublicEventResponse(String title, String sport, LocalDateTime startsAt,
                                  String location, int availablePlaces) {
    public PublicEventResponse {
        availablePlaces = Math.max(0, availablePlaces);
    }
}
