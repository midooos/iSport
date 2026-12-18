package com.isport.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
class EventFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private String suffix;
    private String sport;
    private String token;
    private User organizer;
    private LocalDate demain;
    private LocalDate dansTroisJours;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        sport = "sport-" + suffix;
        organizer = userRepository.save(new User("user" + suffix, "user" + suffix + "@mail.com", "hash"));
        token = "Bearer " + jwtService.generateToken(organizer.getId());
        demain = LocalDate.now().plusDays(1);
        dansTroisJours = LocalDate.now().plusDays(3);
    }

    private Event saveEvent(String titre, LocalDate jour, String lieu) {
        Event event = new Event(titre, sport, jour.atTime(LocalTime.of(18, 0)), lieu, 6);
        event.setOrganizer(organizer);
        return eventRepository.save(event);
    }

    private ResultActions search(String... params) throws Exception {
        var request = get("/api/events").param("sport", sport).header("Authorization", token);
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    @Test
    void filtreParDateNeGardeQueCeJour() throws Exception {
        saveEvent("Match demain", demain, "Stade A " + suffix);
        saveEvent("Match dans trois jours", dansTroisJours, "Stade A " + suffix);

        search("date", demain.toString())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].title").value("Match demain"))
            .andExpect(jsonPath("$[0].date").value(demain.toString()));
    }

    @Test
    void filtreParLieuIgnoreLesMajuscules() throws Exception {
        saveEvent("Match Bizerte", demain, "Stade Bizerte " + suffix);
        saveEvent("Match Tunis", demain, "Stade Tunis " + suffix);

        search("location", ("stade bizerte " + suffix).toUpperCase())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].title").value("Match Bizerte"));
    }

    @Test
    void filtreParDateEtLieuEnMemeTemps() throws Exception {
        saveEvent("Bizerte demain", demain, "Stade Bizerte " + suffix);
        saveEvent("Bizerte plus tard", dansTroisJours, "Stade Bizerte " + suffix);
        saveEvent("Tunis demain", demain, "Stade Tunis " + suffix);

        search("date", demain.toString(), "location", "Stade Bizerte " + suffix)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].title").value("Bizerte demain"));
    }

    @Test
    void sansFiltreRenvoieTousLesEvenementsDuSport() throws Exception {
        saveEvent("Premier", demain, "Stade A " + suffix);
        saveEvent("Second", dansTroisJours, "Stade B " + suffix);

        search()
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void unFiltreSansResultatRenvoieUneListeVide() throws Exception {
        saveEvent("Match demain", demain, "Stade A " + suffix);

        search("date", dansTroisJours.toString())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
        search("location", "lieu-inconnu-" + suffix)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void dateInvalideRenvoie400() throws Exception {
        search("date", "pas-une-date")
            .andExpect(status().isBadRequest());
    }

    @Test
    void sansTokenRenvoie401() throws Exception {
        mockMvc.perform(get("/api/events").param("date", demain.toString()))
            .andExpect(status().isUnauthorized());
    }
}
