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

// US-07 : messages d'un événement.
// Tout utilisateur connecté peut lire et écrire, même sans être inscrit :
// la story sert à « décider d'y participer », donc on doit pouvoir poser une question avant.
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
    public List<MessageResponse> findByEvent(Long eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable");
        }
        return messageRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId).stream()
            .map(MessageResponse::from)
            .toList();
    }

    @Transactional
    public MessageResponse post(Long eventId, CreateMessageRequest request, Long currentUserId) {
        Event event = eventRepository.findById(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        User author = userRepository.findById(currentUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));

        EventMessage message = messageRepository.save(new EventMessage(event, author, request.content().trim()));
        return MessageResponse.from(message);
    }
}
