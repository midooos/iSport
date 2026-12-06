package com.isport.controller;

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

// US-07 : GET et POST /api/events/{id}/messages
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
        // Un non-inscrit peut aussi écrire, pour poser une question avant de rejoindre
        User curieux = saveUser("curieux");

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
    void aucunMessageRenvoieUneListeVide() throws Exception {
        mockMvc.perform(get("/api/events/{id}/messages", event.getId()).header("Authorization", token))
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
    }
}
