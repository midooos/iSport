package com.isport.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
import com.isport.repository.EventNotificationRepository;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventNotificationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventNotificationRepository notificationRepository;

    @Autowired
    private JwtService jwtService;

    private String suffix;
    private LocalDate jour;
    private User organisateur;
    private User participant;
    private User autreParticipant;
    private User visiteur;
    private Event event;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        jour = LocalDate.now().plusDays(3);
        organisateur = saveUser("orga");
        participant = saveUser("part");
        autreParticipant = saveUser("autre");
        visiteur = saveUser("visi");
        event = new Event("Match " + suffix, "sport-" + suffix, LocalDateTime.of(jour, LocalTime.of(18, 0)),
            "Stade municipal", 6);
        event.setOrganizer(organisateur);
        event.getParticipants().add(participant);
        event.getParticipants().add(autreParticipant);
        event = eventRepository.save(event);
    }

    private User saveUser(String prefix) {
        return userRepository.save(new User(prefix + suffix, prefix + suffix + "@mail.com", "hash"));
    }

    private String tokenFor(User user) {
        return "Bearer " + jwtService.generateToken(user.getId());
    }

    private String body(String lieu, int places) {
        return "{ \"title\": \"Match " + suffix + "\", \"sport\": \"sport-" + suffix + "\", \"date\": \"" + jour
            + "\", \"time\": \"18:00\", \"location\": \"" + lieu + "\", \"maxParticipants\": " + places + " }";
    }

    private ResultActions modifier(User auteur, String lieu, int places) throws Exception {
        return mockMvc.perform(put("/api/events/{id}", event.getId())
            .header("Authorization", tokenFor(auteur))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body(lieu, places)));
    }

    private ResultActions annuler(User auteur) throws Exception {
        return mockMvc.perform(delete("/api/events/{id}", event.getId()).header("Authorization", tokenFor(auteur)));
    }

    private ResultActions notifications(User lecteur) throws Exception {
        return mockMvc.perform(get("/api/notifications").header("Authorization", tokenFor(lecteur)));
    }

    private ResultActions nonLues(User lecteur) throws Exception {
        return mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", tokenFor(lecteur)));
    }

    @Test
    void modifierPrevientLesInscritsMaisPasLOrganisateur() throws Exception {
        modifier(organisateur, "Salle couverte", 6).andExpect(status().isOk());

        notifications(participant)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].type").value("UPDATED"))
            .andExpect(jsonPath("$[0].eventId").value(event.getId()))
            .andExpect(jsonPath("$[0].eventTitle").value("Match " + suffix))
            .andExpect(jsonPath("$[0].message", containsString("Salle couverte")))
            .andExpect(jsonPath("$[0].read").value(false));
        notifications(autreParticipant).andExpect(jsonPath("$", hasSize(1)));
        notifications(organisateur).andExpect(jsonPath("$", hasSize(0)));
        nonLues(participant).andExpect(jsonPath("$.unread").value(1));
    }

    @Test
    void uneModificationAuxLongueursMaximalesConserveTousLesDetails() throws Exception {
        String titre = "T".repeat(120);
        String sport = "S".repeat(50);
        String lieu = "L".repeat(200);
        String modification = """
            {"title":"%s","sport":"%s","date":"%s","time":"19:30","location":"%s","maxParticipants":2147483647}
            """.formatted(titre, sport, jour, lieu);

        mockMvc.perform(put("/api/events/{id}", event.getId())
                .header("Authorization", tokenFor(organisateur))
                .contentType(MediaType.APPLICATION_JSON)
                .content(modification))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value(titre));

        notifications(participant)
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].eventTitle").value(titre))
            .andExpect(jsonPath("$[0].message", containsString(titre)))
            .andExpect(jsonPath("$[0].message", containsString("nouveau titre")))
            .andExpect(jsonPath("$[0].message", containsString(sport)))
            .andExpect(jsonPath("$[0].message", containsString("19:30")))
            .andExpect(jsonPath("$[0].message", containsString(lieu)))
            .andExpect(jsonPath("$[0].message", containsString("places : 2147483647")));
    }

    @Test
    void lesChangementsDePlacesSontIndiques() throws Exception {
        modifier(organisateur, "Stade municipal", 10).andExpect(status().isOk());

        notifications(participant)
            .andExpect(jsonPath("$[0].message", containsString("places : 10")));
    }

    @Test
    void unNonInscritNeRecoitRien() throws Exception {
        modifier(organisateur, "Salle couverte", 6).andExpect(status().isOk());

        notifications(visiteur).andExpect(jsonPath("$", hasSize(0)));
        nonLues(visiteur).andExpect(jsonPath("$.unread").value(0));
    }

    @Test
    void aucuneNotificationSiRienNeChange() throws Exception {
        modifier(organisateur, "Stade municipal", 6).andExpect(status().isOk());

        notifications(participant).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void annulerPrevientLesInscritsEtLesPlusRecentesViennentEnPremier() throws Exception {
        modifier(organisateur, "Salle couverte", 6).andExpect(status().isOk());
        annuler(organisateur).andExpect(status().is2xxSuccessful());

        notifications(participant)
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].type").value("CANCELLED"))
            .andExpect(jsonPath("$[0].message", containsString("annulé")))
            .andExpect(jsonPath("$[1].type").value("UPDATED"));
        notifications(organisateur).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void marquerUneNotificationCommeLue() throws Exception {
        modifier(organisateur, "Salle couverte", 6).andExpect(status().isOk());
        Long id = notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(participant.getId()).get(0).getId();

        mockMvc.perform(post("/api/notifications/{id}/read", id).header("Authorization", tokenFor(participant)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.read").value(true));

        nonLues(participant).andExpect(jsonPath("$.unread").value(0));
        nonLues(autreParticipant).andExpect(jsonPath("$.unread").value(1));
    }

    @Test
    void toutMarquerCommeLu() throws Exception {
        modifier(organisateur, "Salle couverte", 6).andExpect(status().isOk());
        annuler(organisateur).andExpect(status().is2xxSuccessful());
        nonLues(participant).andExpect(jsonPath("$.unread").value(2));

        mockMvc.perform(post("/api/notifications/read-all").header("Authorization", tokenFor(participant)))
            .andExpect(status().isNoContent());

        nonLues(participant).andExpect(jsonPath("$.unread").value(0));
        nonLues(autreParticipant).andExpect(jsonPath("$.unread").value(2));
    }

    @Test
    void onNePeutPasLireLaNotificationDUnAutre() throws Exception {
        modifier(organisateur, "Salle couverte", 6).andExpect(status().isOk());
        Long id = notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(participant.getId()).get(0).getId();

        mockMvc.perform(post("/api/notifications/{id}/read", id).header("Authorization", tokenFor(visiteur)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Notification introuvable"));
    }

    @Test
    void sansTokenLesRoutesRenvoient401() throws Exception {
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications/unread-count")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/notifications/read-all")).andExpect(status().isUnauthorized());
    }
}
