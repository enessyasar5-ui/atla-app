package com.startup.social.transport.road;

import com.startup.social.entity.StopType;
import com.startup.social.entity.VirtualStop;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

class GoogleRoutesGeometryServiceTest {

    @Test
    void computeRouteCandidates_readsAlternativeAndAvoidHighwayRoutes() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GoogleRoutesGeometryService service = new GoogleRoutesGeometryService(
                builder,
                new TurkishRoadRules(""),
                "https://routes.googleapis.com",
                "test-key"
        );

        server.expect(requestTo("https://routes.googleapis.com/directions/v2:computeRoutes"))
                .andExpect(method(POST))
                .andExpect(header("X-Goog-Api-Key", "test-key"))
                .andRespond(withSuccess("""
                        {
                          "routes": [
                            {
                              "distanceMeters": 1000,
                              "duration": "120s",
                              "polyline": {"encodedPolyline": "???_|B"}
                            },
                            {
                              "distanceMeters": 1200,
                              "duration": "150s",
                              "polyline": {"encodedPolyline": "??g^_|B"}
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://routes.googleapis.com/directions/v2:computeRoutes"))
                .andExpect(method(POST))
                .andExpect(header("X-Goog-Api-Key", "test-key"))
                .andRespond(withSuccess("""
                        {
                          "routes": [
                            {
                              "distanceMeters": 1400,
                              "duration": "170s",
                              "polyline": {"encodedPolyline": "??o}@_|B"}
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<RouteGeometryResult> candidates = service.computeRouteCandidates(
                stop("Origin", 0.0, 0.0),
                stop("Destination", 0.0, 0.02),
                List.of()
        );

        assertEquals(3, candidates.size());
        assertEquals("GOOGLE_ROUTES", candidates.get(0).provider());
        assertEquals("GOOGLE_ROUTES", candidates.get(1).provider());
        assertEquals("GOOGLE_ROUTES_AVOID_HIGHWAYS", candidates.get(2).provider());
        assertEquals(1000, candidates.get(0).distanceMeters());
        assertEquals(120, candidates.get(0).durationSeconds());
        server.verify();
    }

    @Test
    void computeRoute_marksMotorwayStepsAsNoStopRanges() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GoogleRoutesGeometryService service = new GoogleRoutesGeometryService(builder, new TurkishRoadRules(""), "https://routes.googleapis.com", "test-key");

        // ~2226 m rota: 0–556 m mahalle yolu, 556–1670 m O-30 otoyolu, 1670–2226 m şehir caddesi
        server.expect(requestTo("https://routes.googleapis.com/directions/v2:computeRoutes"))
                .andExpect(method(POST))
                .andRespond(withSuccess("""
                        {
                          "routes": [{
                            "distanceMeters": 2226,
                            "duration": "180s",
                            "polyline": {"encodedPolyline": "???o}@?o}@"},
                            "legs": [{
                              "steps": [
                                {"polyline": {"encodedPolyline": "???g^"},
                                 "navigationInstruction": {"maneuver": "DEPART", "instructions": "Kumru Sk. yönünde ilerleyin"}},
                                {"polyline": {"encodedPolyline": "?g^?o}@"},
                                 "navigationInstruction": {"maneuver": "MERGE", "instructions": "İzmir Çevre Yolu/O-30/E87 girin"}},
                                {"polyline": {"encodedPolyline": "?w|A?g^"},
                                 "navigationInstruction": {"maneuver": "TURN_LEFT", "instructions": "İstiklal Cd. yönünde sola dönün"}}
                              ]
                            }]
                          }]
                        }
                        """, MediaType.APPLICATION_JSON));

        RouteGeometryResult route = service.computeRoute(stop("Origin", 0.0, 0.0), stop("Destination", 0.0, 0.02), List.of());

        List<NoStopRange> hard = route.noStopRanges().stream()
                .filter(range -> range.kind() == NoStopRange.Kind.NO_STOP).toList();
        assertEquals(1, hard.size());
        NoStopRange motorway = hard.getFirst();
        // Otoyol adımı 556–1670 m; iki uca 40 m pay eklenir (1670'teki dönüş noktası bu aralığın içinde kalır)
        assertEquals(556 - 40, motorway.startMeters(), 5);
        assertEquals(1670 + 40, motorway.endMeters(), 5);
        // Kumru Sk. ara sokak olarak işaretlenir; adımlar yeniden sınıflandırma için saklanır
        assertEquals(List.of(NoStopRange.Kind.SIDE_STREET), route.noStopRanges().stream()
                .map(NoStopRange::kind).filter(kind -> kind == NoStopRange.Kind.SIDE_STREET).toList());
        assertEquals(3, route.steps().size());
        server.verify();
    }

    private VirtualStop stop(String name, double latitude, double longitude) {
        VirtualStop stop = new VirtualStop();
        stop.setName(name);
        stop.setStopType(StopType.PUBLIC);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(150);
        stop.setActive(true);
        return stop;
    }
}
