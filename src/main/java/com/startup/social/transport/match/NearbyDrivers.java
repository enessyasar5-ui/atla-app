package com.startup.social.transport.match;

import com.startup.social.dto.PassengerIntentNotificationDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.pairing.Pairing;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.trip.Trips;
import com.startup.social.transport.waiting.WaitingPassengers;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Yolcunun önerdiği durağı, yakından geçen sürücülere haber verir. */
@Component
class NearbyDrivers {

    private static final int NOTIFY_RADIUS_METERS = 2_000;

    private final RouteOffers routes;
    private final Trips trips;
    private final People people;
    private final Pairing pairing;
    private final WaitingPassengers waiting;
    private final SimpMessagingTemplate messages;

    NearbyDrivers(RouteOffers routes, Trips trips, People people,
                  Pairing pairing, WaitingPassengers waiting, SimpMessagingTemplate messages) {
        this.routes = routes;
        this.trips = trips;
        this.people = people;
        this.pairing = pairing;
        this.waiting = waiting;
        this.messages = messages;
    }

    void tell(User passenger,
                                                     VirtualStop stop,
                                                     RouteOffer targetRoute,
                                                     double lat,
                                                     double lng) {
        List<TripSession> activeSessions = trips.allActive();
        ContextType passengerContext = passenger.getActiveContext() == null
                ? ContextType.INDIVIDUAL
                : passenger.getActiveContext();
        Optional<CompanyMembership> membership =
                people.membership(passenger);

        Set<Long> blocked = pairing.blockedWith(passenger.getId());
        for (TripSession session : activeSessions) {
            RouteOffer route = session.getRouteOffer();
            if (route == null || route.getDriver() == null || blocked.contains(route.getDriver().getId())) continue;

            // If passenger specified a route, only notify that driver
            if (targetRoute != null && !route.getId().equals(targetRoute.getId())) continue;

            // Baglam + sirket kapsami: kurumsal yolcu yalnizca kendi sirketinin sürücüsüne ulasir
            if (route.getContext() != passengerContext
                    || !routes.visibleTo(route, passengerContext, membership)) continue;

            int distanceMeters = nearestDistanceToRoute(lat, lng, route);
            if (distanceMeters > NOTIFY_RADIUS_METERS) continue;

            PassengerIntentNotificationDTO notification = new PassengerIntentNotificationDTO();
            notification.setPassengerId(passenger.getId());
            notification.setPassengerName(passenger.getFullName() == null ? "Yolcu" : passenger.getFullName().trim().split("\\s+")[0]); // kabul edilene kadar yalnızca ilk ad
            notification.setVirtualStopId(stop.getId());
            notification.setStopName(stop.getName());
            notification.setStopLatitude(lat);
            notification.setStopLongitude(lng);
            notification.setRouteOfferId(route.getId());
            notification.setRouteOriginName(route.getOriginStop() != null ? route.getOriginStop().getName() : "");
            notification.setRouteDestinationName(route.getDestinationStop() != null ? route.getDestinationStop().getName() : "");
            notification.setDistanceMeters(distanceMeters);

            waiting.driverTopic(route).ifPresent(topic -> messages.convertAndSend(topic, notification));
        }
    }

    /** Yolun çizgisine uzaklık (köşe noktalarına değil). */
    private int nearestDistanceToRoute(double lat, double lng, RouteOffer route) {
        List<RouteGeometryPointDTO> path = routes.pathForMatching(route);
        return path.size() < 2 ? Integer.MAX_VALUE : RoutePolylineMatcher.findNearestPoint(path, lat, lng).distanceMeters();
    }
}
