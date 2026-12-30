package com.isport.community;

import com.isport.exception.ApiException;
import java.net.URI;
import java.net.http.*;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import static org.springframework.http.HttpStatus.*;

@Component
class CodeDelivery {
    record Envelope(String email, String code, long expires) {}
    private static final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, Envelope> pending = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    static boolean valid(String email) {
        return email != null && email.length() <= 254
                && email.matches("[a-zA-Z0-9._%+'-]{1,64}@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,63}");
    }

    static boolean supported(String url) {
        return url != null && url.matches("https://script\\.google\\.com/macros/s/[\\w-]{20,250}/exec");
    }

    static String randomKey() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    Envelope claim(String ticket) {
        Envelope data = ticket == null ? null : pending.remove(ticket);
        if (data == null || data.expires() < System.currentTimeMillis())
            throw new ApiException(NOT_FOUND, "Envoi expiré.");
        return data;
    }

    // The remote relay may only redeem an opaque, short-lived ticket issued by this JVM.
    void send(String url, String email, String pin) {
        if (!supported(url) || !valid(email)) throw unavailable();
        String ticket = randomKey();
        pending.put(ticket, new Envelope(email, pin, System.currentTimeMillis() + 25000));
        try {
            var req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(28))
                    .header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"ticket\":\"" + ticket + "\"}")).build();
            var res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200 && "sent".equals(res.body().trim()) && !pending.containsKey(ticket)) return;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            pending.remove(ticket);
        }
        throw unavailable();
    }

    static ApiException unavailable() {
        return new ApiException(SERVICE_UNAVAILABLE, "Envoi indisponible. Réessaie dans quelques minutes.");
    }
}
