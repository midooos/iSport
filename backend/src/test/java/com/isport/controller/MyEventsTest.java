package com.isport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;

import jakarta.persistence.EntityManagerFactory;

// US-20 : GET /api/users/me/events
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MyEventsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private String suffix;
    private User me;
    private User other;
    private String token;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        me = saveUser("moi");
        other = saveUser("autre");
        token = "Bearer " + jwtService.generateToken(me.getId());
    }

    private User saveUser(String prefix) {
        return userRepository.save(new User(prefix + suffix, prefix + suffix + "@mail.com", "hash"));
    }

    private Event saveEvent(String title, LocalDateTime startsAt, User organizer, User... participants) {
        Event event = new Event(title, "Football", startsAt, "Stade municipal", 10);
        event.setOrganizer(organizer);
        for (User participant : participants) {
            event.getParticipants().add(participant);
        }
        return eventRepository.save(event);
    }

    @Test
    void historiqueSepareAVenirEtPassesEtGardeSeulementMesEvenements() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        saveEvent("Organisé à venir", now.plusDays(3), me);
        saveEvent("Inscrit à venir", now.plusDays(1), other, me, other);
        saveEvent("Inscrit passé", now.minusDays(2), other, me);
        saveEvent("Organisé et inscrit passé", now.minusHours(1), me, me);
        // Pas à moi : ni organisateur, ni inscrit
        saveEvent("Pas à moi à venir", now.plusDays(2), other, other);
        saveEvent("Pas à moi passé", now.minusDays(1), other);

        mockMvc.perform(get("/api/users/me/events").header("Authorization", token))
            .andExpect(status().isOk())
            // À venir : du plus proche au plus lointain
            .andExpect(jsonPath("$.upcoming.length()").value(2))
            .andExpect(jsonPath("$.upcoming[0].title").value("Inscrit à venir"))
            .andExpect(jsonPath("$.upcoming[0].joined").value(true))
            .andExpect(jsonPath("$.upcoming[0].participantsCount").value(2))
            .andExpect(jsonPath("$.upcoming[0].organizer.id").value(other.getId()))
            .andExpect(jsonPath("$.upcoming[1].title").value("Organisé à venir"))
            .andExpect(jsonPath("$.upcoming[1].joined").value(false))
            .andExpect(jsonPath("$.upcoming[1].organizer.id").value(me.getId()))
            // Passés : du plus récent au plus ancien, chaque événement une seule fois
            .andExpect(jsonPath("$.past.length()").value(2))
            .andExpect(jsonPath("$.past[0].title").value("Organisé et inscrit passé"))
            .andExpect(jsonPath("$.past[0].joined").value(true))
            .andExpect(jsonPath("$.past[0].organizer.id").value(me.getId()))
            .andExpect(jsonPath("$.past[1].title").value("Inscrit passé"));
    }

    @Test
    void lesEvenementsAnnulesSontExclusDeChaqueListe() throws Exception {
        Event past = saveEvent("Passé annulé", LocalDateTime.now().minusDays(1), other, me);
        Event future = saveEvent("À venir annulé", LocalDateTime.now().plusDays(1), me);
        past.cancel();
        future.cancel();
        eventRepository.saveAll(java.util.List.of(past, future));

        mockMvc.perform(get("/api/users/me/events").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.upcoming").isEmpty())
            .andExpect(jsonPath("$.past").isEmpty());
    }

    @Test
    void sansEvenementRenvoieDeuxListesVides() throws Exception {
        saveEvent("Pas à moi", LocalDateTime.now().plusDays(1), other, other);

        mockMvc.perform(get("/api/users/me/events").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.upcoming").isEmpty())
            .andExpect(jsonPath("$.past").isEmpty());
    }

    @Test
    void historiqueFaitUneSeuleRequeteSql() throws Exception {
        // 10 passés (il y a 1 à 10 jours) et 10 à venir (dans 1 à 10 jours)
        for (int i = 0; i < 20; i++) {
            int days = i < 10 ? -(i + 1) : i - 9;
            saveEvent("Match " + i, LocalDateTime.now().plusDays(days), i % 2 == 0 ? me : other, me, other);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/api/users/me/events").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.upcoming.length()").value(10))
            .andExpect(jsonPath("$.past.length()").value(10));

        assertEquals(1, statistics.getPrepareStatementCount(),
            "GET /api/users/me/events doit faire une seule requête SQL (pas de N+1)");
    }

    @Test
    void sansTokenRenvoie401() throws Exception {
        mockMvc.perform(get("/api/users/me/events"))
            .andExpect(status().isUnauthorized());
    }
}
