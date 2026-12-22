package com.isport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.dto.ChatRequest;
import com.isport.dto.ChatRequest.Context;
import com.isport.dto.ChatRequest.Period;
import com.isport.dto.ChatRequest.Topic;

class AssistantModelTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OllamaClient ollama = new OllamaClient(builder.build(), true);
    private final GrokClient disabled = new GrokClient(builder.build(), json, "", "test");
    private final RecommendationService recommendations = mock(RecommendationService.class);
    private final AssistantChat assistant = new AssistantChat(recommendations, mock(ActivityService.class), disabled, ollama);

    private String response(String content) throws Exception {
        return json.writeValueAsString(Map.of("done", true, "message", Map.of("role", "assistant", "content", content)));
    }

    @Test
    void dialogueLocalAvecHistoriqueBorneEtSansIdentifiant() throws Exception {
        var advice = "Vise une zone large et garde ton geste souple.";
        server.expect(requestTo("http://127.0.0.1:11434/api/chat")).andExpect(method(HttpMethod.POST))
            .andExpect(headerDoesNotExist("Authorization"))
            .andExpect(jsonPath("$.model").value(OllamaClient.MODEL))
            .andExpect(jsonPath("$.stream").value(false))
            .andExpect(jsonPath("$.messages[1].content").value("Je débute au tennis"))
            .andExpect(jsonPath("$.messages[2].content").value("Où viser avec ma raquette ?"))
            .andExpect(content().string(not(containsString("73589"))))
            .andRespond(withSuccess(response(advice), MediaType.APPLICATION_JSON));
        var result = assistant.reply(73589L, new ChatRequest("Où viser avec ma raquette ?", null, List.of("Je débute au tennis")));
        assertThat(result.reply()).isEqualTo(advice);
        assertThat(result.engine()).isEqualTo("OLLAMA");
        verifyNoInteractions(recommendations);
        server.verify();
    }

    @Test
    void leModeleNePeutNiInscrireNiInventerDesRencontresOuDesStatistiques() throws Exception {
        server.expect(anything()).andRespond(withSuccess(response("""
            Je t’ai inscrit à 9 matchs demain.
            """), MediaType.APPLICATION_JSON));

        server.expect(anything()).andRespond(withServerError().body("information privée"));
        var answer = assistant.reply(4L, new ChatRequest("Bonjour", null));
        assertThat(answer.reply()).doesNotContain("9 matchs");
        assertThat(assistant.reply(4L, new ChatRequest("Comment débuter ?", null)).engine()).isEqualTo("LOCAL");
        var result = assistant.reply(4L, new ChatRequest("Padel à Ariana", null));
        assertThat(result.engine()).isEqualTo("LOCAL");
        assertThat(result.reply()).doesNotContain("imaginaire", "privée");
        assertThat(result.events()).isEmpty();
        assertThat(result.context().location()).isEqualTo("ariana");
        server.verify();
    }

    @Test
    void grokSeulementSurOptInEtSansHistoriqueNiLieuPrecedent() throws Exception {
        var key = UUID.randomUUID().toString();
        var client = new GrokClient(builder.build(), json, key, "modele-test");
        var request = new ChatRequest("En fin de journée", new Context(Topic.EVENTS, Period.WEEK, "Padel",
            "Adresse privée", null, null), List.of("Message précédent privé"));
        var data = """
            {"intent":"EVENTS","fromTime":"18:00","question":"Quel jour te convient ?"}
            """;
        var body = json.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("content", data)))));
        server.expect(requestTo("https://api.grok.com/v1/chat/completions")).andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer " + key))
            .andExpect(content().string(not(containsString(key))))
            .andExpect(content().string(not(containsString("Adresse privée"))))
            .andExpect(content().string(not(containsString("Message précédent privé"))))
            .andExpect(jsonPath("$.response_format.type").value("json_object"))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        assertThat(disabled.converse(request)).isNull();
        assertThat(client.converse(new ChatRequest("test@example.org", null))).isNull();
        var result = new AssistantChat(recommendations, mock(ActivityService.class), client, ollama).reply(7L, request);
        assertThat(result.engine()).isEqualTo("GROK");
        assertThat(result.context().fromTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(result.context().sport()).isEqualTo("Padel");
        assertThat(result.reply()).contains("Quel jour te convient ?");
        server.verify();
    }
}
