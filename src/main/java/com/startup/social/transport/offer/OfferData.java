package com.startup.social.transport.offer;

import com.startup.social.account.PersonalData;
import com.startup.social.entity.RouteOffer;
import com.startup.social.repository.RouteOfferRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** Yolun çizgisi sürücünün evinden başlar; bu yüzden o da silinir. */
@Component
class OfferData implements PersonalData {

    private final RouteOfferRepository routes;

    OfferData(RouteOfferRepository routes) {
        this.routes = routes;
    }

    @Override
    public String name() {
        return "offeredRoutes";
    }

    @Override
    public Object export(Long userId) {
        return routes.findAllByDriver_Id(userId).stream()
                .map(route -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("departureTime", route.getDepartureTime());
                    row.put("from", route.getOriginStop().getName());
                    row.put("to", route.getDestinationStop().getName());
                    row.put("notes", route.getNotes());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        for (RouteOffer route : routes.findAllByDriver_Id(userId)) {
            route.setNotes(null);
            route.setRouteEncodedPolyline(null);
            route.setRoutePathJson(null);
            route.setRouteStepsJson(null);
            route.setNoStopRangesJson(null);
        }
    }
}
