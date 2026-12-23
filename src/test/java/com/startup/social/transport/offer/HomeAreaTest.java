package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.transport.road.PolylineEncoder;
import com.startup.social.transport.road.RoutePolylineMatcher;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeAreaTest {

    private static final RouteGeometryPointDTO WORK = point(38.449, 27.204);

    @Test
    void theLineNeverStartsNextToTheHome() {
        Random random = new Random(7);
        for (int i = 0; i < 2_000; i++) {
            RouteGeometryPointDTO home = point(38.60 + random.nextDouble() * 0.02, 27.06 + random.nextDouble() * 0.02);
            // Sokak evin birkaç on metre ötesinde olabilir, kutunun dışında bile
            RouteGeometryPointDTO street = point(home.getLatitude() - random.nextDouble() * 0.0005, home.getLongitude() + random.nextDouble() * 0.0005);
            RouteGeometryPointDTO first = HomeArea.around(home.getLatitude(), home.getLongitude(), street)
                    .pathAfter(List.of(street, WORK)).getFirst();
            assertTrue(meters(home, first) > 80, "çizgi evin " + meters(home, first) + " m yanında başlıyor");
        }
    }

    @Test
    void neighboursGetTheSameArea() {
        HomeArea one = HomeArea.around(38.6012, 27.0712, null);
        HomeArea other = HomeArea.around(38.6041, 27.0743, null);
        assertEquals(one, other);
    }

    @Test
    void aRouteInsideTheAreaIsNotShown() {
        assertEquals(List.of(), HomeArea.around(38.6012, 27.0712, null).pathAfter(List.of(point(38.6012, 27.0712), point(38.6030, 27.0730))));
    }

    @Test
    void aRouteThatStartsSomewhereElseStaysAsItIs() {
        List<RouteGeometryPointDTO> path = List.of(point(38.55, 27.11), WORK);
        assertSame(path, HomeArea.around(38.6012, 27.0712, path.getFirst()).pathAfter(path));
    }

    @Test
    void theLineIsWrittenLikeGoogleWritesIt() { // örnek: Google'ın kendi belgesi
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@",
                PolylineEncoder.encode(List.of(point(38.5, -120.2), point(40.7, -120.95), point(43.252, -126.453))));
    }

    private static double meters(RouteGeometryPointDTO a, RouteGeometryPointDTO b) {
        return RoutePolylineMatcher.distanceMeters(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude());
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        return new RouteGeometryPointDTO(latitude, longitude);
    }
}
