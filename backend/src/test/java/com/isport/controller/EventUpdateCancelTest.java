package com.isport.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventUpdateCancelTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private String suffix;
    private User organizer;
    private User autre;
    private String tokenOrganizer;
    private String tokenAutre;
    private Event event;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        organizer = saveUser("orga");
        autre = saveUser("autre");
        tokenOrganizer = tokenFor(organizer);
        tokenAutre = tokenFor(autre);
        event = new Event("Match " + suffix, "sport-" + suffix, LocalDateTime.now().plusDays(2), "Stade municipal", 4);
        event.setOrganizer(organizer);
        event = eventRepository.save(event);
    }

    private User saveUser(String prefix) {
        return userRepository.save(new User(prefix + suffix, prefix + suffix + "@mail.com", "hash"));
    }

    private String tokenFor(User user) {
        return "Bearer " + jwtService.generateToken(user.getId());
    }

    private String body(String titre, int places) {
        return "{ \"title\": \"" + titre + "\", \"sport\": \"sport-" + suffix + "\", \"date\": \""
            + LocalDate.now().plusDays(5) + "\", \"time\": \"20:30\", \"location\": \"Salle couverte\", "
            + "\"maxParticipants\": " + places + " }";
    }

    private ResultActions modifier(Long id, String authorization, String json) throws Exception {
        return mockMvc.perform(put("/api/events/{id}", id)
            .header("Authorization", authorization)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json));
    }

    private ResultActions annuler(Long id, String authorization) throws Exception {
        return mockMvc.perform(delete("/api/events/{id}", id).header("Authorization", authorization));
    }

    @Test
    void lOrganisateurModifieSonEvenement() throws Exception {
        modifier(event.getId(), tokenOrganizer, body("Titre modifié", 8))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(event.getId()))
            .andExpect(jsonPath("$.title").value("Titre modifié"))
            .andExpect(jsonPath("$.location").value("Salle couverte"))
            .andExpect(jsonPath("$.time").value("20:30"))
            .andExpect(jsonPath("$.maxParticipants").value(8));

        mockMvc.perform(get("/api/events").param("sport", "sport-" + suffix).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Titre modifié"));
    }

    @Test
    void unAutreUtilisateurNePeutPasModifier() throws Exception {
        modifier(event.getId(), tokenAutre, body("Titre pirate", 8))
            .andExpect(status().isForbidden());

        assertTrue(eventRepository.findById(event.getId()).orElseThrow().getTitle().startsWith("Match "));
    }

    @Test
    void modificationInvalideRenvoie400() throws Exception {
        modifier(event.getId(), tokenOrganizer, body(" ", 8))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Le titre est obligatoire"));
        modifier(event.getId(), tokenOrganizer, body("Titre", 1))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Il faut au moins 2 participants"));
    }

    @Test
    void modifierUnEvenementInconnuRenvoie404() throws Exception {
        modifier(Long.MAX_VALUE, tokenOrganizer, body("Titre", 8))
            .andExpect(status().isNotFound());
    }

    @Test
    void modifierSansTokenRenvoie401() throws Exception {
        mockMvc.perform(put("/api/events/{id}", event.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("Titre", 8)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void lOrganisateurAnnuleSonEvenement() throws Exception {
        annuler(event.getId(), tokenOrganizer)
            .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/api/events").param("sport", "sport-" + suffix).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unAutreUtilisateurNePeutPasAnnuler() throws Exception {
        annuler(event.getId(), tokenAutre)
            .andExpect(status().isForbidden());

        assertTrue(eventRepository.findById(event.getId()).isPresent());
        mockMvc.perform(get("/api/events").param("sport", "sport-" + suffix).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void annulerUnEvenementInconnuRenvoie404() throws Exception {
        annuler(Long.MAX_VALUE, tokenOrganizer)
            .andExpect(status().isNotFound());
    }

    @Test
    void annulerSansTokenRenvoie401() throws Exception {
        mockMvc.perform(delete("/api/events/{id}", event.getId()))
            .andExpect(status().isUnauthorized());
    }
}
