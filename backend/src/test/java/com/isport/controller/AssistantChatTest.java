package com.isport.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.dto.ChatRequest;
import com.isport.dto.ChatRequest.Period;
import com.isport.dto.ChatResponse;
import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;
import com.isport.service.ActivityService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssistantChatTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired JwtService jwt;
    @Autowired ActivityService activity;

    private User player() {
        String login = UUID.randomUUID().toString();
        return users.save(new User(login, login + "@example.org", "hash"));
    }

    private Event create(String sport, LocalDateTime date, String place, User creator, User... players) {
        var event = new Event("Match", sport, date, place, 2);
        event.setOrganizer(creator);
        event.getParticipants().addAll(List.of(players));
        return events.save(event);
    }

    private String auth(User user) {
        return "Bearer " + jwt.generateToken(user.getId());
    }

    private ResultActions send(User user, ChatRequest body) throws Exception {
        return mvc.perform(post("/api/assistant/chat").header("Authorization", auth(user))
            .contentType("application/json").content(json.writeValueAsBytes(body)));
    }

    private ChatResponse ask(User user, String msg, ChatResponse previous) throws Exception {
        var response = send(user, new ChatRequest(msg, previous == null ? null : previous.context()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.engine").value("LOCAL"))
            .andReturn().getResponse();
        return json.readValue(response.getContentAsByteArray(), ChatResponse.class);
    }

    @Test
    void protegeEtBorneLesMessages() throws Exception {
        mvc.perform(post("/api/assistant/chat").contentType("application/json").content("{}"))
            .andExpect(status().isUnauthorized());
        send(player(), new ChatRequest(" ", null)).andExpect(status().isBadRequest());
        send(player(), new ChatRequest("a".repeat(401), null)).andExpect(status().isBadRequest());
        send(player(), new ChatRequest("Actualiser", new ChatRequest.Context(ChatRequest.Topic.EVENTS,
            Period.ANY, null, "v".repeat(81), null, null))).andExpect(status().isBadRequest());
    }

    @Test
    void conseilsDeDebutantEtRelanceSansConfondreTennisEtPadel() throws Exception {
        var me = player();
        var question = "Comment débuter au tennis ?";
        assertThat(ask(me, question, null).reply()).contains("mini-tennis");
        assertThat(ask(me, "Comment mieux communiquer sur le terrain ?", null).reply()).contains("partenaire");
        send(me, new ChatRequest("Et pour le service ?", null, List.of(question)))
            .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("lancer de balle")))
            .andExpect(jsonPath("$.activity").doesNotExist());
        send(me, new ChatRequest("Et pour le service ?", null, List.of("Je débute au padel")))
            .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("rebondir")));
        assertThat(ask(me, "نحب نتعلم التنس، شنوة تنصحني؟", null).reply()).contains("الشبكة");
        assertThat(ask(me, "nheb nal3eb padel fi Ariana ba3d 18h", null).context().fromTime()).hasToString("18:00");
        assertThat(ask(me, "9adech men match 3malt chhar hedha", null).context().period()).isEqualTo(Period.MONTH);
    }

    @Test
    void affineLaRecherchePuisRelitLesPlacesApresInscription() throws Exception {
        var me = player();
        var friend = player();
        var date = LocalDate.now().plusDays(1).atTime(19, 30);
        var target = create("Padel", date, "Club Nord, Ariana", friend);
        var other = create("Padel", date, "Club du Lac, Tunis", friend);
        create("Padel", date.minusHours(2), "Ariana", friend);
        create("Tennis", date, "Ariana", friend);
        create("Padel", date, "Ariana", friend, me);
        create("Padel", date, "Ariana", friend, friend, player());
        create("Padel", date, "Ariana", friend).cancel();
        var past = create("Padel", date.minusDays(3), "Ariana", friend, me);

        var first = ask(me, "Je veux jouer au padel après 18h à Ariana", null);
        assertThat(first.context().location()).isEqualTo("ariana");
        var arabic = ask(me, "نحب نلعب بادل في أريانة بعد 18h", null);
        assertThat(arabic.context()).isEqualTo(first.context());
        assertThat(arabic.reply()).contains("ماتشات");
        assertThat(ask(me, "شنوة نشاطي هالشهر؟", null).context().period()).isEqualTo(Period.MONTH);
        assertThat(first.events()).extracting(item -> item.event().id()).containsExactly(target.getId());
        assertThat(first.events().get(0).reason()).contains("inscriptions passées");
        var next = ask(me, "Et à Tunis plutôt ?", first);
        assertThat(next.context().fromTime()).hasToString("18:00");
        assertThat(next.events()).extracting(item -> item.event().id()).containsExactly(other.getId());
        assertThat(ask(me, "Et avant 19h ?", next).events()).isEmpty();
        assertThat(ask(me, "Et demain ?", next).events()).hasSize(1);
        assertThat(ask(me, "après 25h", next).reply()).contains("invalide");
        assertThat(ask(me, "à Sfax", first).events()).isEmpty();
        assertThat(ask(me, "partout", first).events()).hasSize(2);

        mvc.perform(post("/api/events/{id}/join", target.getId()).header("Authorization", auth(me)))
            .andExpect(status().isOk());
        assertThat(ask(me, "Actualiser", first).events()).isEmpty();
        mvc.perform(post("/api/events/{id}/join", past.getId()).header("Authorization", auth(friend)))
            .andExpect(status().isConflict());
    }

    @Test
    void compteParDateDeDebutSansMelangerLesRolesLesComptesOuLesAnnulations() throws Exception {
        var me = player();
        var friend = player();
        var today = LocalDate.now();
        create("Padel", today.atStartOfDay(), "Tunis", me, me);
        create("Tennis", today.atTime(10, 0), "Tunis", me, friend);
        create("Running", today.atTime(11, 0), "Tunis", friend, me).cancel();
        create("Tennis", today.plusDays(1).atStartOfDay(), "Tunis", friend, me);
        var response = ask(me, "Combien de rencontres ai-je organisées aujourd’hui ?", null);
        var stats = response.activity();
        assertThat(stats.registered().total()).isEqualTo(1);
        assertThat(stats.registered().bySport()).containsExactly(Map.entry("padel", 1L));
        assertThat(stats.organized().total()).isEqualTo(2);
        assertThat(ask(friend, "Actualiser", response).activity().organized().total()).isZero();
        assertThat(ask(me, "Et ce mois-ci ?", response).context().period()).isEqualTo(Period.MONTH);
        assertThat(ask(me, "Mes inscriptions cette semaine", null).context().period()).isEqualTo(Period.WEEK);
    }

    @Test
    void semaineDuLundiAuDimancheEtMoisAvecChangementDAnnee() {
        var me = player();
        var now = LocalDateTime.parse("2027-01-01T12:00");
        for (String date : List.of("2026-12-27T23:59", "2026-12-28T00:00", "2027-01-01T12:00",
                "2027-01-03T23:59", "2027-01-04T00:00", "2027-02-01T00:00")) {
            create("Tennis", LocalDateTime.parse(date), "Tunis", me, me);
        }
        var week = activity.overview(me.getId(), Period.WEEK, now);
        assertThat(week.firstDay()).hasToString("2026-12-28");
        assertThat(week.lastDay()).hasToString("2027-01-03");
        assertThat(week.organized().started()).isEqualTo(2);
        assertThat(week.registered().upcoming()).isEqualTo(1);
        var month = activity.overview(me.getId(), Period.MONTH, now);
        assertThat(month.registered().started()).isEqualTo(1);
        assertThat(month.organized().upcoming()).isEqualTo(2);
    }
}
