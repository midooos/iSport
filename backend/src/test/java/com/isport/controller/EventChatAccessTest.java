package com.isport.controller;

import static org.hamcrest.Matchers.matchesPattern;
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
class EventChatAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private String suffix;
    private User organisateurA;
    private User organisateurB;
    private User participantA;
    private Event eventA;
    private Event eventB;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        organisateurA = saveUser("orgaa");
        organisateurB = saveUser("orgab");
        participantA = saveUser("partia");
        eventA = saveEvent("Match A", organisateurA, participantA);
        eventB = saveEvent("Match B", organisateurB);
    }

    private User saveUser(String prefix) {
        return userRepository.save(new User(prefix + suffix, prefix + suffix + "@mail.com", "hash"));
    }

    private Event saveEvent(String titre, User organisateur, User... inscrits) {
        Event event = new Event(titre + " " + suffix, "Football", LocalDateTime.now().plusDays(1), "Stade municipal", 6);
        event.setOrganizer(organisateur);
        for (User inscrit : inscrits) {
            event.getParticipants().add(inscrit);
        }
        return eventRepository.save(event);
    }

    private String tokenFor(User user) {
        return "Bearer " + jwtService.generateToken(user.getId());
    }

    private ResultActions postMessage(Event event, User auteur, String content) throws Exception {
        return mockMvc.perform(post("/api/events/{id}/messages", event.getId())
            .header("Authorization", tokenFor(auteur))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{ \"content\": \"" + content + "\" }"));
    }

    private ResultActions readMessages(Event event, User lecteur) throws Exception {
        return mockMvc.perform(get("/api/events/{id}/messages", event.getId()).header("Authorization", tokenFor(lecteur)));
    }

    @Test
    void lesMessagesNeSontPasMelangesEntreDeuxEvenements() throws Exception {
        postMessage(eventA, organisateurA, "Message pour A").andExpect(status().isCreated());
        postMessage(eventB, organisateurB, "Message pour B").andExpect(status().isCreated());

        readMessages(eventA, organisateurA)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].content").value("Message pour A"));
        readMessages(eventB, organisateurB)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].content").value("Message pour B"));
    }

    @Test
    void unParticipantDUnEvenementNAPasAccesAuChatDUnAutre() throws Exception {
        readMessages(eventB, participantA).andExpect(status().isForbidden());
        postMessage(eventB, participantA, "Je ne suis pas inscrit ici").andExpect(status().isForbidden());
    }

    @Test
    void lOrganisateurDUnAutreEvenementEstUnTiers() throws Exception {
        readMessages(eventA, organisateurB).andExpect(status().isForbidden());
        postMessage(eventA, organisateurB, "Je ne suis pas l'organisateur de A").andExpect(status().isForbidden());
    }

    @Test
    void unParticipantInscritPeutLireEtEcrire() throws Exception {
        postMessage(eventA, participantA, "Je serai là").andExpect(status().isCreated());

        readMessages(eventA, organisateurA)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].content").value("Je serai là"))
            .andExpect(jsonPath("$[0].author.login").value("partia" + suffix));
    }

    @Test
    void leContenuEstNettoyeDesEspacesAvantEtApres() throws Exception {
        postMessage(eventA, organisateurA, "   Bonjour   ")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.content").value("Bonjour"));
    }

    @Test
    void lAuteurEtLHorodatageSontRenvoyes() throws Exception {
        postMessage(eventA, organisateurA, "Rendez-vous à 18h")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").exists())
            .andExpect(jsonPath("$.author.id").value(organisateurA.getId()))
            .andExpect(jsonPath("$.author.login").value("orgaa" + suffix))
            .andExpect(jsonPath("$.sentAt", matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}")));
    }
}
