package com.isport.service;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.isport.entity.Event;
import com.isport.entity.EventMessage;
import com.isport.entity.User;
import com.isport.repository.EventMessageReadRepository;
import com.isport.repository.EventMessageRepository;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class EventMessageServiceTest {

    @Mock
    private EventMessageRepository messageRepository;

    @Mock
    private EventMessageReadRepository readRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private EventMessageService service;

    @Test
    void utiliseLeDernierMessageRenvoyeCommeRepereDeLecture() {
        Long eventId = 10L;
        Long userId = 3L;
        Long messageId = 99L;
        LocalDateTime sentAt = LocalDateTime.of(2026, 12, 22, 11, 0);
        Event event = org.mockito.Mockito.mock(Event.class);
        User user = org.mockito.Mockito.mock(User.class);
        EventMessage message = org.mockito.Mockito.mock(EventMessage.class);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(event.getId()).thenReturn(eventId);
        when(event.getOrganizer()).thenReturn(user);
        when(user.getId()).thenReturn(userId);
        when(messageRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId))
            .thenReturn(List.of(message));
        when(message.getId()).thenReturn(messageId);
        when(message.getCreatedAt()).thenReturn(sentAt);
        when(message.getContent()).thenReturn("Bonjour");
        when(message.getAuthor()).thenReturn(user);
        when(user.getLogin()).thenReturn("user");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        service.findByEvent(eventId, userId);

        verify(readRepository).markRead(eventId, userId, sentAt, messageId);
    }

    @Test
    void uneListeVideNeFaitPasAvancerLeRepereDeLecture() {
        Long eventId = 10L;
        Long userId = 3L;
        Event event = org.mockito.Mockito.mock(Event.class);
        User user = org.mockito.Mockito.mock(User.class);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(event.getOrganizer()).thenReturn(user);
        when(user.getId()).thenReturn(userId);
        when(messageRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId))
            .thenReturn(List.of());

        service.findByEvent(eventId, userId);

        verify(readRepository, never()).markRead(
            org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.any(LocalDateTime.class),
            org.mockito.ArgumentMatchers.anyLong());
    }
}
