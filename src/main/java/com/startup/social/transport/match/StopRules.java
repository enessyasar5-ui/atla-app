package com.startup.social.transport.match;

import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.RouteOffer;
import com.startup.social.exception.ConflictException;
import com.startup.social.feature.hazard.StopHazards;
import com.startup.social.transport.objection.StopObjections;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteView;
import com.startup.social.transport.road.NightRule;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.OwnStop;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Bir rotada nerede durulabilir ve yolcunun kendi seçtiği yer uygun mu? */
@Component
class StopRules {

    private final RouteOffers routes;
    private final StopHazards hazards;
    private final StopObjections objections;
    private final NightRule night;
    private final FeatureFlags features;

    StopRules(RouteOffers routes, StopHazards hazards, StopObjections objections,
              NightRule night, FeatureFlags features) {
        this.routes = routes;
        this.hazards = hazards;
        this.objections = objections;
        this.night = night;
        this.features = features;
    }

    /** Yol kuralları ve sürücülerin "burada durulmaz" bildirimleri birlikte. */
    List<NoStopRange> ranges(RouteView view) {
        List<NoStopRange> ranges = new ArrayList<>(view.noStopRanges());
        ranges.addAll(hazards.rangesFor(view.path()));
        return night.ranges(ranges);
    }

    OwnStop ownStop(RouteOffer route, double latitude, double longitude) {
        RouteView view = routes.viewForOthers(route);
        List<RouteGeometryPointDTO> path = view.path();
        if (path.size() < 2) {
            throw new ConflictException("ROUTE_GEOMETRY_MISSING", "Rotanın yolu henüz hesaplanmadı");
        }
        OwnStop spot = OwnStop.check(path, ranges(view), latitude, longitude);
        return spot.disputable() && objections.approvedNear(latitude, longitude) ? spot.approved() : spot;
    }

    OwnStop requireOwnStop(RouteOffer route, RideRequestCreateRequestDTO request) {
        features.require("own-stop");
        OwnStop own = ownStop(route, request.getPickupLatitude(), request.getPickupLongitude());
        if (own.verdict() == OwnStop.Verdict.FORBIDDEN) {
            throw new ConflictException("OWN_STOP_FORBIDDEN", "Bu noktada yolcu alınamaz: " + own.reason());
        }
        if (own.verdict() == OwnStop.Verdict.DOUBTFUL && !request.isOwnPickupConfirmed()) {
            throw new ConflictException("OWN_STOP_NEEDS_CONFIRMATION", "Yolun türü belli değil; uyarıyı onaylaman gerekiyor");
        }
        return own;
    }
}
