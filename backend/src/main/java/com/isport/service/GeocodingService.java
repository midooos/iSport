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
// Le service externe est le risque de la story, donc :
// - on géolocalise une seule fois, à la création de l'événement, et on garde le résultat en base
//   (la politique d'usage de Nominatim demande de ne pas répéter les mêmes requêtes) ;
// - délai court (3 s) ; en cas d'erreur, de lieu inconnu ou de service coupé, on renvoie « vide »
//   et l'événement est créé quand même, sans carte ;
// - désactivable avec app.geocoding.enabled=false (c'est le cas dans les tests).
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
                            @Value("${app.geocoding.enabled:true}") boolean enabled,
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
                    .queryParam("q", place.trim())
                    .queryParam("format", "jsonv2")
                    .queryParam("limit", 1)
                    .build())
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
            return Optional.of(new Coordinates(Double.parseDouble(first.lat()), Double.parseDouble(first.lon())));
        } catch (RestClientException | NumberFormatException e) {
            // Pas de carte pour cet événement, mais la création ne doit pas échouer pour ça
            log.warn("Géolocalisation impossible pour « {} » : {}", place, e.getMessage());
            return Optional.empty();
        }
    }
}
