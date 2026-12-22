package com.isport.dto;

import java.util.Comparator;
import java.util.List;

import com.isport.entity.Event;

// US-07 : détail d'un événement (GET /api/events/{id}).
// Mêmes champs que l'objet événement (voir docs/api-contract.md),
// plus la position du lieu pour la carte et la liste des participants.
public record EventDetailResponse(
    Long id,
    String title,
    String sport,
    String date,
    String time,
    String location,
    Double latitude,
    Double longitude,
    int maxParticipants,
    int participantsCount,
    String status,
    EventResponse.Organizer organizer,
    boolean joined,
    List<Participant> participants) {

    public record Participant(Long id, String login) {
    }

    public static EventDetailResponse from(Event event, Long currentUserId) {
        EventResponse summary = EventResponse.from(event, currentUserId);

        List<Participant> participants = event.getParticipants().stream()
            .map(user -> new Participant(user.getId(), user.getLogin()))
            .sorted(Comparator.comparing(Participant::login, String.CASE_INSENSITIVE_ORDER))
            .toList();

        return new EventDetailResponse(
            summary.id(),
            summary.title(),
            summary.sport(),
            summary.date(),
            summary.time(),
            summary.location(),
            event.getLatitude(),
            event.getLongitude(),
            summary.maxParticipants(),
            summary.participantsCount(),
            summary.status(),
            summary.organizer(),
            summary.joined(),
            participants);
    }
}
