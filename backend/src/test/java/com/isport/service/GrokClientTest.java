package com.isport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.dto.EventResponse;

class GrokClientTest {
    private final ObjectMapper json = new ObjectMapper();
    private final String key = UUID.randomUUID().toString();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final GrokClient client = new GrokClient(builder.build(), json, key, "modele-test");
    private final List<EventResponse> candidates = List.of(new EventResponse(12L, "Privé", "Tennis",
        "2099-01-12", "18:00", "Adresse privée", 4, 0, "OUVERT",
        new EventResponse.Organizer(42L, "identifiant-prive"), false));

    @Test
    void valideLesPropositionsEtGardeLaCleDansLEntete() throws Exception {
        String data = """
            {"recommendations":[{"id":999,"reason":"inconnu"},{"id":"12","reason":"texte"},
            {"id":12,"reason":"%s"},{"id":12,"reason":"Ton sport favori."},{"id":12,"reason":"doublon"}]}
            """.formatted(key);
        String body = json.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("content", data)))));
        server.expect(requestTo("https://api.grok.com/v1/chat/completions")).andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer " + key))
            .andExpect(jsonPath("$.model").value("modele-test"))
            .andExpect(content().string(not(containsString(key))))
            .andExpect(content().string(not(containsString("identifiant-prive"))))
            .andExpect(content().string(not(containsString("Adresse privée"))))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        var result = client.rank(Map.of("tennis", 3L), candidates);
        assertThat(result).containsExactly(Map.entry(12L, "Ton sport favori."));
        assertThat(json.writeValueAsString(result)).doesNotContain(key);
        server.verify();
    }

    @Test
    void panneEtReponseMalFormeeDeclenchentLeRepliSansExposerLErreur() {
        server.expect(anything()).andRespond(withServerError().body(key));
        server.expect(anything()).andRespond(withSuccess(
            "{\"choices\":[{\"message\":{\"content\":\"invalide\"}}]}", MediaType.APPLICATION_JSON));
        assertThat(client.rank(Map.of(), candidates)).isEmpty();
        assertThat(client.rank(Map.of(), candidates)).isEmpty();
        server.verify();
    }
}
