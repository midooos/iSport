package com.isport.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

// US-12 : GET et POST /api/events/{id}/messages
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventMessageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private String suffix;
    private User user;
    private String token;
    private Event event;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        user = saveUser("user");
        token = tokenFor(user);
        event = new Event("Match " + suffix, "Football", LocalDateTime.now().plusDays(1), "Stade municipal", 4);
        event.setOrganizer(user);
        event = eventRepository.save(event);
    }

    private User saveUser(String prefix) {
        return userRepository.save(new User(prefix + suffix, prefix + suffix + "@mail.com", "hash"));
    }

    private String tokenFor(User author) {
        return "Bearer " + jwtService.generateToken(author.getId());
    }

    private ResultActions postMessage(Long eventId, String authorization, String content) throws Exception {
        String body = content == null ? "{}" : "{ \"content\": \"" + content + "\" }";
        return mockMvc.perform(post("/api/events/{id}/messages", eventId)
            .header("Authorization", authorization)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    @Test
    void posterUnMessageRenvoie201EtLeMessage() throws Exception {
        postMessage(event.getId(), token, "  Je ramène un ballon.  ")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.content").value("Je ramène un ballon."))
            .andExpect(jsonPath("$.sentAt").isString())
            .andExpect(jsonPath("$.author.id").value(user.getId()))
            .andExpect(jsonPath("$.author.login").value("user" + suffix))
            .andExpect(jsonPath("$.author.email").doesNotExist());
    }

    @Test
    void lesMessagesSontRenvoyesDansLOrdre() throws Exception {
        User curieux = saveUser("curieux");
        mockMvc.perform(post("/api/events/{id}/join", event.getId()).header("Authorization", tokenFor(curieux)))
            .andExpect(status().isOk());

        postMessage(event.getId(), token, "Premier").andExpect(status().isCreated());
        postMessage(event.getId(), tokenFor(curieux), "Il reste des chasubles ?").andExpect(status().isCreated());

        mockMvc.perform(get("/api/events/{id}/messages", event.getId()).header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].content").value("Premier"))
            .andExpect(jsonPath("$[1].content").value("Il reste des chasubles ?"))
            .andExpect(jsonPath("$[1].author.login").value("curieux" + suffix));
    }

    @Test
    void unJoueurNePeutLireEtEcrireQuePendantSonInscription() throws Exception {
        String joueur = tokenFor(saveUser("joueur"));
        String url = "/api/events/" + event.getId();
        postMessage(event.getId(), token, "Rendez-vous à 18h").andExpect(status().isCreated());
        mockMvc.perform(get(url + "/messages").header("Authorization", joueur))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").isString());
        postMessage(event.getId(), joueur, "Bonjour").andExpect(status().isForbidden());
        mockMvc.perform(post(url + "/join").header("Authorization", joueur)).andExpect(status().isOk());
        mockMvc.perform(get(url + "/messages").header("Authorization", joueur))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].content").value("Rendez-vous à 18h"));
        postMessage(event.getId(), joueur, "Je viens").andExpect(status().isCreated());
        mockMvc.perform(post(url + "/leave").header("Authorization", joueur)).andExpect(status().isOk());
        mockMvc.perform(get(url + "/messages").header("Authorization", joueur)).andExpect(status().isForbidden());
        postMessage(event.getId(), joueur, "Après mon départ").andExpect(status().isForbidden());
        mockMvc.perform(get(url + "/messages").header("Authorization", token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void annulerFermeLeChatMemePourLOrganisateur() throws Exception {
        postMessage(event.getId(), token, "Match prévu demain").andExpect(status().isCreated());
        mockMvc.perform(delete("/api/events/{id}", event.getId()).header("Authorization", token))
            .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/{id}/messages", event.getId()).header("Authorization", token))
            .andExpect(status().isNotFound());
        postMessage(event.getId(), token, "Après annulation").andExpect(status().isNotFound());
    }

    @Test
    void aucunMessageRenvoieUneListeVide() throws Exception {
        mockMvc.perform(get("/api/events/{id}/messages", event.getId()).header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void lesMessagesNonLusSontComptesPuisMarquesCommeLus() throws Exception {
        User participant = saveUser("participant");
        String participantToken = tokenFor(participant);
        mockMvc.perform(post("/api/events/{id}/join", event.getId())
                .header("Authorization", participantToken))
            .andExpect(status().isOk());

        postMessage(event.getId(), token, "Nouvelle question").andExpect(status().isCreated());
        postMessage(event.getId(), participantToken, "Je réponds").andExpect(status().isCreated());

        mockMvc.perform(get("/api/events/messages/unread")
                .header("Authorization", participantToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].eventId").value(event.getId()))
            .andExpect(jsonPath("$[0].unreadCount").value(1));

        mockMvc.perform(get("/api/events/{id}/messages", event.getId())
                .header("Authorization", participantToken))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/events/messages/unread")
                .header("Authorization", participantToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void messageVideRenvoie400() throws Exception {
        postMessage(event.getId(), token, "   ")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Le message est vide"));
        postMessage(event.getId(), token, null)
            .andExpect(status().isBadRequest());
    }

    @Test
    void messageTropLongRenvoie400() throws Exception {
        postMessage(event.getId(), token, "a".repeat(501))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Le message ne doit pas dépasser 500 caractères"));
        postMessage(event.getId(), token, "a".repeat(500))
            .andExpect(status().isCreated());
    }

    @Test
    void evenementInconnuRenvoie404() throws Exception {
        postMessage(Long.MAX_VALUE, token, "Bonjour")
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/{id}/messages", Long.MAX_VALUE).header("Authorization", token))
            .andExpect(status().isNotFound());
    }

    @Test
    void sansTokenRenvoie401() throws Exception {
        mockMvc.perform(get("/api/events/{id}/messages", event.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/events/{id}/messages", event.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"content\": \"Bonjour\" }"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/events/messages/unread"))
            .andExpect(status().isUnauthorized());
    }
}
