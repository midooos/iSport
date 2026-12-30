package com.isport.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.isport.dto.CreateEventRequest;
import com.isport.dto.MyEventsResponse;
import com.isport.dto.EventResponse;
import com.isport.dto.EventDetailResponse;
import com.isport.dto.ParticipantResponse;
import com.isport.dto.PublicEventResponse;
import com.isport.entity.Event;
import com.isport.entity.EventNotificationType;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.EventRepository;
import com.isport.repository.EventSummary;
import com.isport.repository.UserRepository;

@Service
public class EventService {

    private final EventRepository eventRepository;
    @org.springframework.beans.factory.annotation.Autowired private com.isport.community.Community community;
    private final UserRepository userRepository;
    private final GeocodingService geocodingService;
    private final EventNotificationService notifications;

    private static final DateTimeFormatter NOTIFICATION_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    public EventService(EventRepository eventRepository, UserRepository userRepository,
                        GeocodingService geocodingService, EventNotificationService notifications) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.geocodingService = geocodingService;
        this.notifications = notifications;
    }

    // US-05 : créer un événement ; l'utilisateur connecté en est l'organisateur
    // US-07 : le lieu est géolocalisé une fois ici, pour la carte du détail.
    // Pas de @Transactional sur cette méthode : on n'ouvre pas de transaction pendant l'appel
    // au service externe (chaque appel au repository a sa propre transaction).
    public EventResponse create(CreateEventRequest request, Long currentUserId) {
        LocalDateTime startsAt = LocalDateTime.of(request.date(), request.time());
        if (startsAt.isBefore(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La date de l'événement est déjà passée");
        }

        User organizer = userRepository.findById(currentUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));

        Event event = new Event(
            request.title().trim(),
            request.sport().trim(),
            startsAt,
            request.location().trim(),
            request.maxParticipants());
        event.setOrganizer(organizer);
        geocodingService.geocode(event.getPlace())
            .ifPresent(position -> event.setCoordinates(position.latitude(), position.longitude()));

        return EventResponse.from(eventRepository.save(event), currentUserId);
    }

    // US-07 : détail d'un événement (lieu, participants), même s'il est déjà passé
    @Transactional(readOnly = true)
    public EventDetailResponse findDetail(Long eventId, Long currentUserId) {
        Event event = eventRepository.findDetailById(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        return EventDetailResponse.from(event, currentUserId);
    }

    @Transactional
    public EventResponse join(Long eventId, Long currentUserId) {
        Event event = eventRepository.findByIdForUpdate(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));

        if (!event.getStartsAt().isAfter(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cet événement a déjà commencé");
        }
        if (event.getParticipants().stream().anyMatch(user -> currentUserId.equals(user.getId()))) {
            throw new ApiException(HttpStatus.CONFLICT, "Vous participez déjà à cet événement");
        }
        if (event.getParticipants().size() >= event.getMaxParticipants()) {
            throw new ApiException(HttpStatus.CONFLICT, "L'événement est complet");
        }

        User user = userRepository.findById(currentUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));
        event.getParticipants().add(user);
        community.membership(event, currentUserId, true);

        return EventResponse.from(event, currentUserId);
    }

    @Transactional
    public EventResponse leave(Long eventId, Long currentUserId) {
        Event event = eventRepository.findByIdForUpdate(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));

        User participant = event.getParticipants().stream()
            .filter(user -> currentUserId.equals(user.getId()))
            .findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Vous ne participez pas à cet événement"));
        event.getParticipants().remove(participant);
        community.membership(event, currentUserId, false);

        return EventResponse.from(event, currentUserId);
    }

    // Même verrou que join/leave pour vérifier la capacité et l'annulation sans course.
    private Event lockOwnedEvent(Long id, Long userId) {
        Event event = eventRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        if (event.getOrganizer() == null || !userId.equals(event.getOrganizer().getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Seul l'organisateur peut modifier ou annuler cet événement");
        }
        if (!event.getStartsAt().isAfter(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cet événement a déjà commencé");
        }
        return event;
    }

    @Transactional
    public EventResponse update(Long id, CreateEventRequest request, Long userId) {
        Event event = lockOwnedEvent(id, userId);
        LocalDateTime start = LocalDateTime.of(request.date(), request.time());
        if (!start.isAfter(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La date de l'événement est déjà passée");
        }
        if (request.maxParticipants() < event.getParticipants().size()) {
            throw new ApiException(HttpStatus.CONFLICT, "La capacité est inférieure au nombre d'inscrits");
        }
        List<String> changes = describeChanges(event, request, start);
        event.setTitle(request.title().trim());
        event.setSport(request.sport().trim());
        event.setStartsAt(start);
        event.setPlace(request.location().trim());
        event.setMaxParticipants(request.maxParticipants());
        if (!changes.isEmpty()) {
            community.promote(event);
            community.changed(event);
            notifications.notifyParticipants(event, EventNotificationType.UPDATED,
                "L'événement « " + event.getTitle() + " » a été modifié : " + String.join(" ; ", changes) + ".");
        }
        return EventResponse.from(event, userId);
    }

    // US-14 : liste lisible de ce qui change, pour le message envoyé aux inscrits
    private List<String> describeChanges(Event event, CreateEventRequest request, LocalDateTime start) {
        List<String> changes = new ArrayList<>();
        if (!event.getTitle().equals(request.title().trim())) {
            // Le nouveau titre figure déjà dans l'en-tête. Le répéter peut dépasser les 500 caractères.
            changes.add("nouveau titre");
        }
        if (!event.getSport().equals(request.sport().trim())) {
            changes.add("sport : " + request.sport().trim());
        }
        if (!event.getStartsAt().equals(start)) {
            changes.add("date : " + start.format(NOTIFICATION_DATE));
        }
        if (!event.getPlace().equals(request.location().trim())) {
            changes.add("lieu : " + request.location().trim());
        }
        if (event.getMaxParticipants() != request.maxParticipants()) {
            changes.add("places : " + request.maxParticipants());
        }
        return changes;
    }

    @Transactional
    public void cancel(Long id, Long userId) {
        Event event = lockOwnedEvent(id, userId);
        event.cancel();
        community.cancelled(event);
        notifications.notifyParticipants(event, EventNotificationType.CANCELLED,
            "L'événement « " + event.getTitle() + " » a été annulé par l'organisateur.");
    }

    @Transactional(readOnly = true)
    public List<PublicEventResponse> publicPreview(String sport) {
        String key = sport == null || sport.isBlank() ? null : Event.toSportKey(sport);
        return eventRepository.publicPreview(LocalDateTime.now(), key, Pageable.ofSize(3));
    }

    // US-06 et US-15 : événements à venir, éventuellement filtrés par sport
    @Transactional(readOnly = true)
    public List<EventResponse> findUpcoming(String sport, LocalDate date, String location,
                                             Long currentUserId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from = date == null
            ? now
            : now.isAfter(date.atStartOfDay()) ? now : date.atStartOfDay();
        LocalDateTime to = date == null ? null : date.plusDays(1).atStartOfDay();
        String sportKey = sport == null || sport.isBlank() ? null : Event.toSportKey(sport);
        String locationPattern = location == null || location.isBlank()
            ? null
            : "%" + location.trim() + "%";

        // Une seule requête SQL, quel que soit le nombre d'événements et de participants
        List<EventSummary> rows;
        if (to == null && locationPattern == null) {
            rows = eventRepository.findUpcoming(from, sportKey, currentUserId);
        }
        else if (to == null) {
            rows = eventRepository.findUpcomingByLocation(
                from, sportKey, locationPattern, currentUserId);
        }
        else if (locationPattern == null) {
            rows = eventRepository.findUpcomingByDate(
                from, to, sportKey, currentUserId);
        }
        else {
            rows = eventRepository.findUpcomingByDateAndLocation(
                from, to, sportKey, locationPattern, currentUserId);
        }

        return rows.stream()
            .map(EventResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<EventResponse> findHistory(Long currentUserId) {
        return eventRepository.findHistory(LocalDateTime.now(), currentUserId).stream()
            .map(EventResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<ParticipantResponse> findParticipants(Long eventId) {
        eventRepository.findById(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        return eventRepository.findParticipants(eventId);
    }

    // US-20 : historique de l'utilisateur connecté (événements qu'il organise ou auxquels il participe)
    // Une seule requête SQL, triée par date ; on sépare ensuite « à venir » et « passés ».
    @Transactional(readOnly = true)
    public MyEventsResponse findMyEvents(Long currentUserId) {
        LocalDateTime now = LocalDateTime.now();
        List<EventResponse> upcoming = new ArrayList<>();
        List<EventResponse> past = new ArrayList<>();

        for (EventSummary row : eventRepository.findByOrganizerOrParticipant(currentUserId)) {
            if (row.startsAt().isBefore(now)) {
                past.add(EventResponse.from(row));
            } else {
                upcoming.add(EventResponse.from(row));
            }
        }
        // Les passés du plus récent au plus ancien : le dernier match joué en premier
        Collections.reverse(past);

        return new MyEventsResponse(upcoming, past);
    }
}
