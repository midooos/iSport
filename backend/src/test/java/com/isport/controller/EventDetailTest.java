package com.isport.controller;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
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
class EventDetailTest {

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
    private User visiteur;
    private String tokenOrganizer;
    private String tokenVisiteur;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        organizer = userRepository.save(new User("orga" + suffix, "orga" + suffix + "@mail.com", "hash"));
        visiteur = userRepository.save(new User("visiteur" + suffix, "visiteur" + suffix + "@mail.com", "hash"));
        tokenOrganizer = "Bearer " + jwtService.generateToken(organizer.getId());
        tokenVisiteur = "Bearer " + jwtService.generateToken(visiteur.getId());
    }

    private Event saveEvent(LocalDateTime startsAt, int maxParticipants, User... inscrits) {
        Event event = new Event("Match " + suffix, "sport-" + suffix, startsAt, "Stade municipal", maxParticipants);
        event.setOrganizer(organizer);
        for (User inscrit : inscrits) {
            event.getParticipants().add(inscrit);
        }
        return eventRepository.save(event);
    }

    @Test
    void leDetailRenvoieTousLesChampsDuContrat() throws Exception {
        Event event = saveEvent(LocalDateTime.of(2099, 12, 5, 18, 0), 4);

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(event.getId()))
            .andExpect(jsonPath("$.title").value("Match " + suffix))
            .andExpect(jsonPath("$.sport").value("sport-" + suffix))
            .andExpect(jsonPath("$.date").value("2099-12-05"))
            .andExpect(jsonPath("$.time").value("18:00"))
            .andExpect(jsonPath("$.location").value("Stade municipal"))
            .andExpect(jsonPath("$.maxParticipants").value(4))
            .andExpect(jsonPath("$.participantsCount").value(0))
            .andExpect(jsonPath("$.status").value("OUVERT"))
            .andExpect(jsonPath("$.organizer.id").value(organizer.getId()))
            .andExpect(jsonPath("$.organizer.login").value("orga" + suffix))
            .andExpect(jsonPath("$.joined").value(false));
    }

    @Test
    void joinedDependDeLUtilisateurConnecte() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(2), 4, organizer);

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.joined").value(true))
            .andExpect(jsonPath("$.participantsCount").value(1));

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", tokenVisiteur))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.joined").value(false))
            .andExpect(jsonPath("$.participantsCount").value(1));
    }

    @Test
    void leStatutDevientCompletQuandToutesLesPlacesSontPrises() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(2), 2, organizer, visiteur);

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", tokenVisiteur))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.participantsCount").value(2))
            .andExpect(jsonPath("$.status").value("COMPLET"));
    }

    @Test
    void unEvenementPasseResteConsultable() throws Exception {
        Event event = saveEvent(LocalDateTime.now().minusDays(1), 4, organizer);

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(event.getId()));
    }

    @Test
    void unEvenementInconnuRenvoie404() throws Exception {
        mockMvc.perform(get("/api/events/{id}", Long.MAX_VALUE).header("Authorization", tokenOrganizer))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Événement introuvable"));
    }

    @Test
    void laListeDesParticipantsContientLeurIdEtLeurLogin() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(2), 4, organizer, visiteur);

        mockMvc.perform(get("/api/events/{id}/participants", event.getId()).header("Authorization", tokenVisiteur))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[*].id", hasItems(organizer.getId().intValue(), visiteur.getId().intValue())))
            .andExpect(jsonPath("$[*].login", hasItems("orga" + suffix, "visiteur" + suffix)));
    }

    @Test
    void sansParticipantLaListeEstVide() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(2), 4);

        mockMvc.perform(get("/api/events/{id}/participants", event.getId()).header("Authorization", tokenOrganizer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void lesParticipantsDUnEvenementInconnuRenvoient404() throws Exception {
        mockMvc.perform(get("/api/events/{id}/participants", Long.MAX_VALUE).header("Authorization", tokenOrganizer))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Événement introuvable"));
    }

    @Test
    void sansTokenLeDetailRenvoie401() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(2), 4);

        mockMvc.perform(get("/api/events/{id}", event.getId()))
            .andExpect(status().isUnauthorized());
    }
}
