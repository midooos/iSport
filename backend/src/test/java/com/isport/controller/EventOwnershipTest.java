package com.isport.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.UUID;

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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventOwnershipTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired JwtService jwt;
    private String owner;
    private String member;
    private String url;

    private User player() {
        String login = UUID.randomUUID().toString();
        return users.save(new User(login, login + "@example.org", "hash"));
    }

    @BeforeEach
    void prepare() {
        User creator = player();
        User other = player();
        owner = "Bearer " + jwt.generateToken(creator.getId());
        member = "Bearer " + jwt.generateToken(other.getId());
        Event event = new Event("Match", "Foot", LocalDateTime.now().plusDays(1), "Lac", 5);
        event.setOrganizer(creator);
        event.getParticipants().addAll(java.util.List.of(creator, other, player()));
        url = "/api/events/" + events.save(event).getId();
    }

    private String body(int capacity) {
        return """
            {"title":" Tournoi ","sport":"Padel","date":"2099-12-05","time":"18:00",
             "location":"Tunis","maxParticipants":%d}
            """.formatted(capacity);
    }

    @Test
    void preserveLesInscritsEtRecalculeLeStatut() throws Exception {
        mvc.perform(put(url).header("Authorization", member).contentType("application/json").content(body(3)))
            .andExpect(status().isForbidden());
        mvc.perform(put(url).header("Authorization", owner).contentType("application/json").content(body(2)))
            .andExpect(status().isConflict());
        mvc.perform(put(url).header("Authorization", owner).contentType("application/json").content(body(3)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Tournoi"))
            .andExpect(jsonPath("$.participantsCount").value(3)).andExpect(jsonPath("$.status").value("COMPLET"));
        mvc.perform(get("/api/events").header("Authorization", owner))
            .andExpect(status().isOk());
    }

    @Test
    void seulLeCreateurAnnuleEtLesInscriptionsSontEnsuiteBloquees() throws Exception {
        mvc.perform(delete(url)).andExpect(status().isUnauthorized());
        mvc.perform(delete(url).header("Authorization", member)).andExpect(status().isForbidden());
        mvc.perform(delete(url).header("Authorization", owner)).andExpect(status().isNoContent());
        mvc.perform(post(url + "/join").header("Authorization", member)).andExpect(status().isNotFound());
        mvc.perform(delete(url).header("Authorization", owner)).andExpect(status().isNotFound());
        mvc.perform(get("/api/events").header("Authorization", owner))
            .andExpect(status().isOk());
    }
}
