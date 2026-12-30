package com.isport.community;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.exception.ApiException;
import io.jsonwebtoken.Jwts;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.*;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.*;
import org.springframework.stereotype.Component;
import static org.springframework.http.HttpStatus.*;

@Component
class GoogleIdentity {
    record Account(String sub, String email, boolean authoritative) {}
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private Map<String, RSAPublicKey> keys = Map.of();
    private long refreshAt, lastAttempt;

    GoogleIdentity(ObjectMapper json) { this.json = json; }

    Account verify(String token, String audience, String nonce) {
        try {
            if (token == null || token.length() > 8192) throw invalid();
            var header = json.readTree(Base64.getUrlDecoder().decode(token.substring(0, token.indexOf('.'))));
            if (!"RS256".equals(header.path("alg").asText()) || !header.hasNonNull("kid")) throw invalid();
            var key = key(header.get("kid").asText());
            if (key == null) throw invalid();
            var claims = Jwts.parser().verifyWith(key).requireAudience(audience).require("nonce", nonce)
                    .require("email_verified", true).build().parseSignedClaims(token).getPayload();
            if (!Set.of("accounts.google.com", "https://accounts.google.com").contains(claims.getIssuer())
                    || claims.getExpiration() == null || claims.getSubject() == null
                    || claims.getSubject().isBlank() || claims.getSubject().length() > 255
                    || claims.getAudience().size() != 1
                    || (claims.containsKey("azp") && !audience.equals(claims.get("azp")))) throw invalid();
            String email = claims.get("email", String.class).toLowerCase(Locale.ROOT);
            if (!CodeDelivery.valid(email)) throw invalid();
            return new Account(claims.getSubject(), email, email.endsWith("@gmail.com")
                    || (claims.get("hd") instanceof String domain && !domain.isBlank()));
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw invalid();
        }
    }

    private static ApiException invalid() {
        return new ApiException(UNAUTHORIZED, "Connexion Google non validée. Réessaie avec ton compte Google.");
    }

    // Only Google's fixed JWK endpoint can supply a signing key. Never use jku/x5u from a token.
    synchronized RSAPublicKey key(String kid) {
        long now = System.currentTimeMillis();
        if (now < refreshAt && keys.containsKey(kid)) return keys.get(kid);
        if (now - lastAttempt < 30000) return now < refreshAt ? keys.get(kid) : null;
        lastAttempt = now;
        try {
            var request = HttpRequest.newBuilder(URI.create("https://www.googleapis.com/oauth2/v3/certs"))
                    .timeout(Duration.ofSeconds(6)).GET().build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IllegalStateException();
            Map<String, RSAPublicKey> updated = new HashMap<>();
            for (var jwk : json.readTree(response.body()).path("keys")) {
                if (!"RSA".equals(jwk.path("kty").asText()) || !"RS256".equals(jwk.path("alg").asText())
                        || !"sig".equals(jwk.path("use").asText())) continue;
                var spec = new RSAPublicKeySpec(integer(jwk.get("n").asText()), integer(jwk.get("e").asText()));
                updated.put(jwk.get("kid").asText(), (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec));
            }
            if (updated.isEmpty()) throw new IllegalStateException();
            keys = updated;
            refreshAt = now + 3600000;
            return keys.get(kid);
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ApiException(SERVICE_UNAVAILABLE, "Google est momentanément inaccessible.");
        }
    }

    private static BigInteger integer(String encoded) {
        return new BigInteger(1, Base64.getUrlDecoder().decode(encoded));
    }
}
