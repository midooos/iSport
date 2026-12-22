package com.isport.service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// US-07 : transforme le lieu saisi (« Stade municipal, Tunis ») en coordonnées pour la carte.
// Service externe : Nominatim (OpenStreetMap), gratuit et sans clé d'API.
//
// Le géocodage est facultatif. La carte peut toujours utiliser le nom du lieu.
@Service
public class GeocodingService {

    private static final Logger log = LoggerFactory.getLogger(GeocodingService.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    public record Coordinates(double latitude, double longitude) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record NominatimPlace(String lat, String lon) {
    }

    private final RestClient restClient;
    private final boolean enabled;

    @Autowired
    public GeocodingService(RestClient.Builder builder,
                            @Value("${app.geocoding.enabled:false}") boolean enabled,
                            @Value("${app.geocoding.url:https://nominatim.openstreetmap.org}") String baseUrl) {
        this(configure(builder.requestFactory(requestFactoryWithTimeout()), baseUrl).build(), enabled);
    }

    // Utilisé par les tests, avec un faux serveur (MockRestServiceServer)
    GeocodingService(RestClient restClient, boolean enabled) {
        this.restClient = restClient;
        this.enabled = enabled;
    }

    static RestClient.Builder configure(RestClient.Builder builder, String baseUrl) {
        return builder
            .baseUrl(baseUrl)
            // Nominatim refuse les requêtes sans User-Agent qui identifie l'application
            .defaultHeader("User-Agent", "iSport/1.0 (projet etudiant)");
    }

    private static SimpleClientHttpRequestFactory requestFactoryWithTimeout() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        return requestFactory;
    }

    public Optional<Coordinates> geocode(String place) {
        if (!enabled || place == null || place.isBlank()) {
            return Optional.empty();
        }

        try {
            List<NominatimPlace> results = restClient.get()
                .uri(uri -> uri.path("/search")
                    .queryParam("q", "{place}")
                    .queryParam("format", "jsonv2")
                    .queryParam("limit", 1)
                    .build(place.trim()))
                .header("Accept-Language", "fr")
                .retrieve()
                .body(new ParameterizedTypeReference<List<NominatimPlace>>() { });

            if (results == null || results.isEmpty()) {
                return Optional.empty();
            }
            NominatimPlace first = results.get(0);
            if (first == null || first.lat() == null || first.lon() == null) {
                return Optional.empty();
            }
            double lat = Double.parseDouble(first.lat());
            double lon = Double.parseDouble(first.lon());
            if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) {
                return Optional.empty();
            }
            return Optional.of(new Coordinates(lat, lon));
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("Géocodage indisponible, création sans coordonnées ({})", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
