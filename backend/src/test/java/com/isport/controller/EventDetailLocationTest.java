package com.isport.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;
import com.isport.service.GeocodingService;
import com.isport.service.GeocodingService.Coordinates;

// US-07 : GET /api/events/{id}
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventDetailLocationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    // Pas d'appel réseau : on choisit ce que « trouve » le service de géolocalisation
    @MockitoBean
    private GeocodingService geocodingService;

    private String suffix;
    private User organizer;
    private String token;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        organizer = saveUser("orga");
        token = tokenFor(organizer);
        when(geocodingService.geocode(anyString())).thenReturn(Optional.empty());
    }

    private User saveUser(String prefix) {
        return userRepository.save(new User(prefix + suffix, prefix + suffix + "@mail.com", "hash"));
    }

    private String tokenFor(User user) {
        return "Bearer " + jwtService.generateToken(user.getId());
    }

    private Event saveEvent(LocalDateTime startsAt, User... participants) {
        Event event = new Event("Match " + suffix, "Football", startsAt, "Stade municipal", 4);
        event.setOrganizer(organizer);
        for (User participant : participants) {
            event.getParticipants().add(participant);
        }
        return eventRepository.save(event);
    }

    @Test
    void detailRenvoieLEvenementSesParticipantsEtSaPosition() throws Exception {
        User zoe = saveUser("zoe");
        User ali = saveUser("ali");
        Event event = saveEvent(LocalDateTime.now().plusDays(2).withNano(0), zoe, ali);
        event.setCoordinates(36.8442, 10.2735);
        eventRepository.save(event);

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(event.getId()))
            .andExpect(jsonPath("$.title").value("Match " + suffix))
            .andExpect(jsonPath("$.location").value("Stade municipal"))
            .andExpect(jsonPath("$.latitude").value(36.8442))
            .andExpect(jsonPath("$.longitude").value(10.2735))
            .andExpect(jsonPath("$.maxParticipants").value(4))
            .andExpect(jsonPath("$.participantsCount").value(2))
            .andExpect(jsonPath("$.status").value("OUVERT"))
            .andExpect(jsonPath("$.organizer.login").value("orga" + suffix))
            .andExpect(jsonPath("$.joined").value(false))
            // triés par login : ali avant zoe
            .andExpect(jsonPath("$.participants.length()").value(2))
            .andExpect(jsonPath("$.participants[0].login").value("ali" + suffix))
            .andExpect(jsonPath("$.participants[0].id").value(ali.getId()))
            .andExpect(jsonPath("$.participants[1].login").value("zoe" + suffix))
            // l'email des participants n'est pas exposé
            .andExpect(jsonPath("$.participants[0].email").doesNotExist());
    }

    @Test
    void detailIndiqueSiLUtilisateurParticipe() throws Exception {
        User participant = saveUser("joueur");
        Event event = saveEvent(LocalDateTime.now().plusDays(1), participant);

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", tokenFor(participant)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.joined").value(true));
    }

    @Test
    void lieuNonGeolocaliseRenvoieDesCoordonneesNulles() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(1));

        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.latitude").isEmpty())
            .andExpect(jsonPath("$.longitude").isEmpty())
            .andExpect(jsonPath("$.participants").isEmpty());
    }

    @Test
    void creationGeolocaliseLeLieuPourLaCarte() throws Exception {
        when(geocodingService.geocode("Stade municipal")).thenReturn(Optional.of(new Coordinates(36.8, 10.18)));
        String body = """
            { "title": "Match", "sport": "Football", "date": "%s", "time": "18:00",
              "location": "Stade municipal", "maxParticipants": 10 }
            """.formatted(LocalDate.now().plusDays(3));

        String response = mockMvc.perform(post("/api/events")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Number id = com.jayway.jsonpath.JsonPath.read(response, "$.id");

        mockMvc.perform(get("/api/events/{id}", id.longValue()).header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.latitude").value(36.8))
            .andExpect(jsonPath("$.longitude").value(10.18));
    }

    @Test
    void unChangementDeLieuEffaceUniquementLesAnciennesCoordonnees() throws Exception {
        Event event = saveEvent(LocalDateTime.now().plusDays(3));
        event.setCoordinates(36.8, 10.18);
        eventRepository.save(event);
        String body = """
            { "title": "Foot", "sport": "Football", "date": "%s", "time": "18:00",
              "location": "Stade municipal", "maxParticipants": 4 }
            """.formatted(LocalDate.now().plusDays(3));
        mockMvc.perform(put("/api/events/{id}", event.getId()).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", token))
            .andExpect(jsonPath("$.latitude").value(36.8))
            .andExpect(jsonPath("$.longitude").value(10.18));

        mockMvc.perform(put("/api/events/{id}", event.getId()).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body.replace("Stade municipal", "Parc")))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/events/{id}", event.getId()).header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.location").value("Parc"))
            .andExpect(jsonPath("$.latitude").isEmpty())
            .andExpect(jsonPath("$.longitude").isEmpty());
    }
}
