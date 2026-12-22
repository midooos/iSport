package com.isport.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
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
class UserStatsTest {
    private static final String STATS = "/api/users/me/stats";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired JwtService jwt;

    private User player() {
        String login = UUID.randomUUID().toString();
        return users.save(new User(login, login + "@example.org", "hash"));
    }

    private String token(User user) {
        return "Bearer " + jwt.generateToken(user.getId());
    }

    private Event match(int days, User organizer, User... participants) {
        Event event = new Event("Match", "Tennis", LocalDateTime.now().plusDays(days), "Tunis", 4);
        event.setOrganizer(organizer);
        event.getParticipants().addAll(List.of(participants));
        return events.save(event);
    }

    private void expectStats(User user, int created, int joined) throws Exception {
        mvc.perform(get(STATS).header("Authorization", token(user)))
            .andExpect(status().isOk())
            .andExpect(content().json("""
                {"created":%d,"joined":%d}
                """.formatted(created, joined), JsonCompareMode.STRICT));
    }

    @Test
    void compteLesDeuxRolesParComptePourLePasseEtLeFutur() throws Exception {
        User me = player();
        User other = player();
        match(-1, me, me, other);
        match(1, me);
        match(-2, other, me);
        match(2, other, me, other);
        match(3, other);
        match(4, me, me, other).cancel();

        expectStats(me, 2, 3);
        expectStats(other, 3, 2);
        expectStats(player(), 0, 0);
    }

    @Test
    void quitterUnEvenementConserveLeCompteurDeCreation() throws Exception {
        User me = player();
        Event event = match(1, me, me);
        expectStats(me, 1, 1);
        mvc.perform(post("/api/events/{id}/leave", event.getId()).header("Authorization", token(me)))
            .andExpect(status().isOk());
        expectStats(me, 1, 0);
    }

    @Test
    void refuseUneSessionAbsenteOuInvalide() throws Exception {
        mvc.perform(get(STATS)).andExpect(status().isUnauthorized());
        mvc.perform(get(STATS).header("Authorization", "Bearer invalide"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void refuseLeJetonDUnCompteSupprime() throws Exception {
        User me = player();
        String authorization = token(me);
        users.delete(me);
        mvc.perform(get(STATS).header("Authorization", authorization))
            .andExpect(status().isUnauthorized());
    }
}
