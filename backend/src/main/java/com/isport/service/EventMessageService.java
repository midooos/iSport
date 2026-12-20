package com.isport.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.isport.dto.CreateMessageRequest;
import com.isport.dto.MessageResponse;
import com.isport.entity.Event;
import com.isport.entity.EventMessage;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.EventMessageRepository;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;

// US-12 : les droits sont réévalués à chaque lecture et à chaque envoi.
@Service
public class EventMessageService {

    private final EventMessageRepository messageRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;

    public EventMessageService(EventMessageRepository messageRepository, EventRepository eventRepository,
                               UserRepository userRepository) {
        this.messageRepository = messageRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> findByEvent(Long eventId, Long currentUserId) {
        Event event = eventRepository.findById(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        requireAccess(event, currentUserId);
        return messageRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId).stream()
            .map(MessageResponse::from)
            .toList();
    }

    @Transactional
    public MessageResponse post(Long eventId, CreateMessageRequest request, Long currentUserId) {
        // Sérialise l'envoi avec un départ ou une annulation simultanés.
        Event event = eventRepository.findByIdForUpdate(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        requireAccess(event, currentUserId);
        User author = userRepository.findById(currentUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));

        EventMessage message = messageRepository.save(new EventMessage(event, author, request.content().trim()));
        return MessageResponse.from(message);
    }

    private void requireAccess(Event event, Long userId) {
        if (event.getOrganizer() != null && userId.equals(event.getOrganizer().getId())) {
            return;
        }
        if (!eventRepository.existsByIdAndParticipants_Id(event.getId(), userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Le chat est réservé aux participants et à l'organisateur");
        }
    }
}
