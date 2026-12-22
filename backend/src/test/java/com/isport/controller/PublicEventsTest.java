package com.isport.controller;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PublicEventsTest {
    @Autowired MockMvc mvc;
    @Autowired EventRepository events;
    @Autowired UserRepository users;

    private final LocalDateTime now = LocalDateTime.now().withNano(0);

    private Event match(String title, String sport, int minutes) {
        return events.save(new Event(title, sport, now.plusMinutes(minutes), "Club, Ariana", 2));
    }

    @Test
    void afficheSeulementTroisRencontresFuturesEtLesPlacesReelles() throws Exception {
        var organizer = users.save(new User("club", "club@example.test", "hash"));
        var player = users.save(new User("joueur", "joueur@example.test", "hash"));
        match("Passé", "Tennis", -10);
        match("Annulé", "Tennis", 1).cancel();
        match("Plus tard", "Basketball", 60);
        var first = match("Premier", "Tennis", 2);
        first.setOrganizer(organizer);
        first.getParticipants().add(player);
        var full = match("Deuxième", "Football", 2);
        full.getParticipants().add(player);
        full.getParticipants().add(organizer);
        match("Troisième", "Padel", 3);

        mvc.perform(get("/api/public/events"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(3)))
            .andExpect(jsonPath("$[0]", aMapWithSize(5)))
            .andExpect(jsonPath("$[0].title").value("Premier"))
            .andExpect(jsonPath("$[0].sport").value("Tennis"))
            .andExpect(jsonPath("$[0].startsAt").isString())
            .andExpect(jsonPath("$[0].location").value("Club, Ariana"))
            .andExpect(jsonPath("$[0].availablePlaces").value(1))
            .andExpect(jsonPath("$[1].title").value("Deuxième"))
            .andExpect(jsonPath("$[1].availablePlaces").value(0))
            .andExpect(jsonPath("$[2].title").value("Troisième"))
            .andExpect(jsonPath("$[2].availablePlaces").value(2));
        mvc.perform(get("/api/public/events").param("sport", " Basketball "))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Plus tard"));
    }

    @Test
    void filtreAvantLaLimiteEtGereUnSportAbsent() throws Exception {
        String sport = UUID.randomUUID().toString();
        for (int i = 1; i <= 4; i++) match("Autre", "Football", i);
        mvc.perform(get("/api/public/events").param("sport", sport))
            .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        match("Cible", sport, 30);
        mvc.perform(get("/api/public/events").param("sport", sport.toUpperCase(java.util.Locale.ROOT)))
            .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].title").value("Cible"));
    }

    @Test
    void gardeLaListeCompleteEtLesActionsPrivees() throws Exception {
        mvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/events/1/join")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/public/events")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/public/events/1")).andExpect(status().isUnauthorized());
    }
}
