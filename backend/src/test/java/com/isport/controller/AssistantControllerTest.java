package com.isport.controller;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssistantControllerTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired JwtService jwt;

    private User player() {
        String login = UUID.randomUUID().toString();
        return users.save(new User(login, login + "@example.org", "hash"));
    }

    private Event create(String sport, String when, User creator, User... players) {
        Event event = new Event("Match", sport, LocalDateTime.parse(when), "Tunis", 2);
        event.setOrganizer(creator);
        event.getParticipants().addAll(java.util.List.of(players));
        return events.save(event);
    }

    @Test
    void exigeUneSession() throws Exception {
        mvc.perform(get("/api/assistant/recommendations")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/assistant/analytics")).andExpect(status().isUnauthorized());
    }

    @Test
    void calculeLesInscriptionsSansConfondreLesAnneesOuLesCreateurs() throws Exception {
        User me = player();
        User friend = player();
        create("Tennis", "2020-03-01T18:00", friend, me);
        create("tennis", "2020-03-02T18:00", me, me, friend);
        create("Padel", "2099-03-01T18:00", friend, me);
        create("Foot", "2099-03-02T18:00", me, friend);
        mvc.perform(get("/api/assistant/analytics").header("Authorization", "Bearer " + jwt.generateToken(me.getId())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.joined").value(3))
            .andExpect(jsonPath("$.created").value(2)).andExpect(jsonPath("$.completed").value(2))
            .andExpect(jsonPath("$.bySport.tennis").value(2)).andExpect(jsonPath("$.bySport.padel").value(1))
            .andExpect(jsonPath("$.bySport.foot").doesNotExist())
            .andExpect(jsonPath("$.byMonth['2020-03']").value(2))
            .andExpect(jsonPath("$.byMonth['2099-03']").value(1));
    }

    @Test
    void sansClePrioriseLesSportsPratiquesEtExclutLesRencontresInaccessibles() throws Exception {
        User me = player();
        User friend = player();
        String sport = UUID.randomUUID().toString();
        create(sport, "2020-01-01T18:00", friend, me);
        create(sport, "2099-01-01T18:00", friend, me);
        create(sport, "2099-01-02T18:00", friend, friend, player());
        Event first = create(sport, "2099-01-03T18:00", friend);
        for (int i = 4; i <= 9; i++) create(sport, "2099-01-0" + i + "T18:00", friend);
        mvc.perform(get("/api/assistant/recommendations")
                .header("Authorization", "Bearer " + jwt.generateToken(me.getId())))
            .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(5)))
            .andExpect(jsonPath("$[0].event.id").value(first.getId()))
            .andExpect(jsonPath("$[*].event.joined", everyItem(is(false))))
            .andExpect(jsonPath("$[*].event.status", everyItem(is("OUVERT"))))
            .andExpect(jsonPath("$[0].reason").isNotEmpty())
            .andExpect(jsonPath("$[0].event.organizer.email").doesNotExist());
    }
}
