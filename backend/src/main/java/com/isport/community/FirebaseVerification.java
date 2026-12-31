package com.isport.community;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.exception.ApiException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;
import static org.springframework.http.HttpStatus.*;

/** Firebase verifies the mailbox only. Neither the iSport password nor its hash leaves Spring. */
@Component
class FirebaseVerification {
    private static final String RETURN = "https://isport-equipe3-9498.pages.dev/register#confirm=";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final Identities identities;

    FirebaseVerification(ObjectMapper json, Identities identities) {
        this.json = json;
        this.identities = identities;
    }

    static boolean configured(String key) {
        return key != null && key.matches("AIza[a-zA-Z0-9_-]{35}");
    }

    private JsonNode post(String key, String action, Map<String, ?> data) {
        if (!configured(key)) throw CodeDelivery.unavailable();
        try {
            var req = HttpRequest.newBuilder(URI.create(
                    "https://identitytoolkit.googleapis.com/v1/accounts:" + action + "?key=" + key))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("X-Firebase-Locale", "fr")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(data))).build();
            var response = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            var body = json.readTree(response.body());
            if (response.statusCode() == 200 && body != null && !body.has("error")) return body;
            String error = body.path("error").path("message").asText();
            if (action.equals("signUp") && error.equals("EMAIL_EXISTS")) return json.createObjectNode();
            if (error.startsWith("TOO_MANY_ATTEMPTS") || error.startsWith("QUOTA_EXCEEDED"))
                throw new ApiException(TOO_MANY_REQUESTS, "Trop de demandes. Réessaie un peu plus tard.");
            if (error.equals("INVALID_EMAIL"))
                throw new ApiException(BAD_REQUEST, "Vérifie ton adresse e-mail.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException e) {
            // Provider errors may include the key or token. Never propagate their details.
        }
        throw CodeDelivery.unavailable();
    }

    // This project is dedicated to verification. Only Spring knows the separate
    // per-address credential, including after a resend or a server restart.
    private String token(String key, String email, boolean create) {
        String secret = identities.digest("firebase-verification-only:" + email);
        var credentials = Map.of("email", email, "password", secret, "returnSecureToken", true);
        if (create) {
            var created = post(key, "signUp", credentials);
            if (!created.path("idToken").asText("").isBlank()) return created.path("idToken").asText();
        }
        var login = post(key, "signInWithPassword", credentials);
        if (!email.equalsIgnoreCase(login.path("email").asText()) || login.path("idToken").asText("").isBlank())
            throw CodeDelivery.unavailable();
        return login.path("idToken").asText();
    }

    void send(String key, String email, String proof) {
        String token = token(key, email, true);
        post(key, "sendOobCode", Map.of("requestType", "VERIFY_EMAIL", "idToken", token,
                "continueUrl", RETURN + proof));
    }

    void check(String key, String email) {
        String token = token(key, email, false);
        var users = post(key, "lookup", Map.of("idToken", token)).path("users");
        if (users.size() != 1 || !users.path(0).path("emailVerified").asBoolean(false)
                || !email.equalsIgnoreCase(users.path(0).path("email").asText()))
            throw new ApiException(BAD_REQUEST, "Ouvre le lien reçu par e-mail et valide ton adresse.");
    }
}
