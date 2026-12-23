package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.transport.road.NoStopRange;

import java.util.List;

/**
 * Rotanın, bakan kişiye gösterilen hâli. Sürücünün evi gizliyse çizgi evin semtinden sonra başlar;
 * durak yasakları ve mesafeler de o çizginin başından sayılır (yoksa aradaki fark evi ele verirdi).
 */
public record RouteView(Ends ends, List<RouteGeometryPointDTO> path, String encodedPolyline,
                        Integer distanceMeters, Integer durationSeconds, List<NoStopRange> noStopRanges) {

    /** @param stopId gizli uçta null: numarasından da bulunamasın */
    public record Place(Long stopId, String name, Double latitude, Double longitude, boolean hidden) {
    }

    public record Ends(Place origin, Place destination) {

        public boolean hidden() {
            return origin.hidden() || destination.hidden();
        }
    }
}
