package com.isport.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.startsWith;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.isport.service.GeocodingService.Coordinates;

// US-07 : la carte dépend d'un service externe (Nominatim).
// On le remplace par un faux serveur pour vérifier les cas où il répond, ne trouve rien ou plante.
class GeocodingServiceTest {

    private MockRestServiceServer server;
    private GeocodingService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GeocodingService(GeocodingService.configure(builder, "http://geo.test").build(), true);
    }

    @Test
    void lieuTrouveRenvoieSesCoordonnees() {
        server.expect(requestTo(startsWith("http://geo.test/search")))
            .andExpect(queryParam("q", "Stade%20municipal%2C%20Tunis"))
            .andExpect(queryParam("format", "jsonv2"))
            .andExpect(header("User-Agent", startsWith("iSport")))
            .andRespond(withSuccess("""
                [{ "lat": "36.8442", "lon": "10.2735", "display_name": "Stade municipal" }]
                """, MediaType.APPLICATION_JSON));

        Optional<Coordinates> result = service.geocode("  Stade municipal, Tunis ");

        assertEquals(Optional.of(new Coordinates(36.8442, 10.2735)), result);
        server.verify();
    }

    @Test
    void lieuInconnuRenvoieVide() {
        server.expect(requestTo(startsWith("http://geo.test/search")))
            .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertTrue(service.geocode("Nulle part").isEmpty());
    }

    @Test
    void serviceEnPanneRenvoieVideSansErreur() {
        server.expect(requestTo(startsWith("http://geo.test/search")))
            .andRespond(withServerError());

        assertTrue(service.geocode("Stade municipal").isEmpty());
    }

    @Test
    void reponseIllisibleRenvoieVide() {
        server.expect(requestTo(startsWith("http://geo.test/search")))
            .andRespond(withSuccess("[{ \"lat\": \"abc\", \"lon\": \"10\" }]", MediaType.APPLICATION_JSON));

        assertTrue(service.geocode("Stade municipal").isEmpty());
    }

    @Test
    void desactiveOuLieuVideNAppellePasLeService() {
        GeocodingService disabled = new GeocodingService(RestClient.builder().build(), false);

        assertTrue(disabled.geocode("Stade municipal").isEmpty());
        assertTrue(service.geocode("   ").isEmpty());
        server.verify();
    }
}
