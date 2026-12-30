package com.isport.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.isport.dto.CreateMessageRequest;
import com.isport.dto.MessageResponse;
import com.isport.dto.UnreadMessageCount;
import com.isport.entity.Event;
import com.isport.entity.EventMessage;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.EventMessageReadRepository;
import com.isport.repository.EventMessageRepository;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;

// US-12 : les droits sont réévalués à chaque lecture et à chaque envoi.
@Service
public class EventMessageService {

    private final EventMessageRepository messageRepository;
    @org.springframework.beans.factory.annotation.Autowired private com.isport.community.Community community;
    private final EventMessageReadRepository readRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;

    public EventMessageService(EventMessageRepository messageRepository,
                               EventMessageReadRepository readRepository,
                               EventRepository eventRepository,
                               UserRepository userRepository) {
        this.messageRepository = messageRepository;
        this.readRepository = readRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public List<MessageResponse> findByEvent(Long eventId, Long currentUserId) {
        Event event = eventRepository.findById(eventId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
        requireAccess(event, currentUserId);
        List<EventMessage> messageList =
            messageRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId);
        var visible = community == null ? messageList : community.filter(currentUserId, eventId, messageList);
        List<MessageResponse> messages = visible.stream()
            .map(MessageResponse::from)
            .toList();
        if (!messageList.isEmpty()) {
            EventMessage lastMessage = messageList.get(messageList.size() - 1);
            markRead(event, currentUserId, lastMessage.getCreatedAt(), lastMessage.getId());
        }
        return messages;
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
        if (community != null) community.changed(event);
        return MessageResponse.from(message);
    }

    @Transactional(readOnly = true)
    public List<UnreadMessageCount> findUnreadCounts(Long currentUserId) {
        userRepository.findById(currentUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));
        if (community != null && !community.settings(currentUserId).messages()) return List.of();
        return messageRepository.countUnreadByUser(currentUserId).stream()
            .map(row -> new UnreadMessageCount(row.getEventId(), row.getEventTitle(), row.getUnreadCount()))
            .toList();
    }

    private void markRead(Event event, Long currentUserId,
                          LocalDateTime lastReadAt, Long lastReadMessageId) {
        userRepository.findById(currentUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));
        readRepository.markRead(event.getId(), currentUserId, lastReadAt, lastReadMessageId);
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
