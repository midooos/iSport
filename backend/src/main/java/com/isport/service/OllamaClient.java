package com.isport.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Semaphore;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import com.fasterxml.jackson.databind.JsonNode;
import com.isport.dto.ChatRequest;

@Component
class OllamaClient {
    static final String URL = "http://127.0.0.1:11434/api/chat";
    static final String MODEL = "qwen3:0.6b";
    private static final String SYSTEM = """
        Tu es iSport. Réponds à la dernière question avec un conseil sportif concret en deux phrases brèves.
        Aucun chiffre. Ne prétends pas connaître les événements ou les comptes. Pas de raisonnement affiché.
        Pour les sports de raquette, privilégie le contrôle puis la puissance. Au tennis, vise le centre du
        terrain à l'entraînement. Au service, stabilise le lancer de balle et vise le carré en diagonale.
        Au padel, joue avec ton partenaire et laisse rebondir la balle sur la vitre quand tu défends.
        Au football, regarde tes partenaires avant une passe. En course, choisis un rythme confortable.
        """;

    private final RestClient client;
    private final boolean enabled;
    // Pas de file d'attente de générations sur le PC de démonstration.
    private final Semaphore available = new Semaphore(1);

    @Autowired
    OllamaClient(@Value("${app.ollama.enabled}") boolean enabled) {
        this(createClient(), enabled);
    }

    OllamaClient(RestClient client, boolean enabled) {
        this.client = client;
        this.enabled = enabled;
    }

    private static RestClient createClient() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1))
            .proxy(HttpClient.Builder.NO_PROXY).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(18));
        return RestClient.builder().requestFactory(factory).build();
    }

    AssistantTurn converse(ChatRequest request) {
        if (!enabled || !available.tryAcquire()) return null;
        try {
            var messages = new ArrayList<Map<String, String>>();
            boolean arabic = ChatFilters.tunisian(ChatFilters.normalize(request.message()));
            String language = arabic ? "أجب بالعربية التونسية بجملة قصيرة عن الرياضة فقط." : "Réponds en français.";
            messages.add(Map.of("role", "system", "content", SYSTEM + language));
            if (request.previous() != null) {
                for (String message : request.previous()) messages.add(Map.of("role", "user", "content", message));
            }
            if (request.context() != null && request.context().sport() != null) {
                messages.add(Map.of("role", "user", "content", "Sport choisi : " + request.context().sport()));
            }
            messages.add(Map.of("role", "user", "content", request.message()));
            var body = Map.of("model", MODEL, "stream", false, "think", false, "messages", messages,
                "options", Map.of("temperature", 0.2, "num_predict", 110, "num_ctx", 2048));
            var result = client.post().uri(URL).contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(JsonNode.class);
            if (result == null || !result.path("done").asBoolean() || result.hasNonNull("error")) return null;
            String answer = result.at("/message/content").asText("").strip();
            if (answer.isBlank() || answer.contains("<think>") || answer.contains("</think>")
                    || "length".equals(result.path("done_reason").asText())) return null;
            var turn = new AssistantTurn(AssistantTurn.Intent.ADVICE, null, null, null, null, null, null, answer);
            return turn.safeAdvice() == null ? null : turn;
        } catch (RestClientException | IllegalArgumentException e) {
            return null;
        } finally {
            available.release();
        }
    }
}
