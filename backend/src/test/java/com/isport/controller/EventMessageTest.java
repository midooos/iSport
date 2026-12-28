package com.isport.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventMessageReadRepository;
import com.isport.repository.EventMessageRepository;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;
import com.isport.service.EventMessageService;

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

    @Autowired
    private EventMessageService eventMessageService;

    @Autowired
    private EventMessageReadRepository eventMessageReadRepository;

    @MockitoSpyBean
    private EventMessageRepository eventMessageRepository;

    @PersistenceContext
    private EntityManager entityManager;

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
            .andExpect(jsonPath("$[0].eventTitle").value(event.getTitle()))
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
    void deuxLecturesConcurrentesPremieresNeCreentQuUneSeuleLigne() throws Exception {
        postMessage(event.getId(), token, "Premier message").andExpect(status().isCreated());
        List<com.isport.entity.EventMessage> messages =
            eventMessageRepository.findByEventIdOrderByCreatedAtAscIdAsc(event.getId());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                eventMessageService.findByEvent(event.getId(), user.getId());
                return null;
            });
            Future<?> second = executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                eventMessageService.findByEvent(event.getId(), user.getId());
                return null;
            });

            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
        }
        finally {
            executor.shutdownNow();
        }

        org.junit.jupiter.api.Assertions.assertEquals(
            messages.get(0).getId(),
            eventMessageReadRepository
                .findByEvent_IdAndUser_Id(event.getId(), user.getId())
                .orElseThrow()
                .getLastReadMessageId());
    }

    @Test
    void unMessageArrivePendantLaLectureSansFaireRegresserLeRepere() throws Exception {
        postMessage(event.getId(), token, "Premier").andExpect(status().isCreated());
        com.isport.entity.EventMessage premier =
            eventMessageRepository.findByEventIdOrderByCreatedAtAscIdAsc(event.getId()).get(0);
        CountDownLatch queryDone = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        doAnswer(invocation -> {
            List<com.isport.entity.EventMessage> messages = entityManager.createQuery(
                "select m from EventMessage m where m.event.id = :eventId "
                    + "order by m.createdAt asc, m.id asc",
                com.isport.entity.EventMessage.class)
                .setParameter("eventId", event.getId())
                .getResultList();
            queryDone.countDown();
            release.await(5, TimeUnit.SECONDS);
            return messages;
        }).when(eventMessageRepository)
            .findByEventIdOrderByCreatedAtAscIdAsc(event.getId());

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<List<com.isport.dto.MessageResponse>> read = executor.submit(
                () -> eventMessageService.findByEvent(event.getId(), user.getId()));
            queryDone.await(5, TimeUnit.SECONDS);

            postMessage(event.getId(), token, "Arrive pendant la lecture")
                .andExpect(status().isCreated());
            release.countDown();

            List<com.isport.dto.MessageResponse> returned = read.get(5, TimeUnit.SECONDS);
            org.junit.jupiter.api.Assertions.assertEquals(1, returned.size());
            org.junit.jupiter.api.Assertions.assertEquals("Premier", returned.get(0).content());
            org.junit.jupiter.api.Assertions.assertEquals(
                premier.getId(),
                eventMessageReadRepository
                    .findByEvent_IdAndUser_Id(event.getId(), user.getId())
                    .orElseThrow()
                    .getLastReadMessageId());
        }
        finally {
            release.countDown();
            executor.shutdownNow();
            reset(eventMessageRepository);
        }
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
