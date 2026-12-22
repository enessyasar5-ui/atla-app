package com.startup.social.transport.match;

import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;
import com.startup.social.transport.road.OwnStop;

import java.util.List;

/**
 * Eşleşme: yolcunun iki noktası ile yoldaki sürücüler. Nerede binilir, ne kadar yürünür, yer var mı.
 * Kendi tablosu yoktur; sonuç her aramada yeniden hesaplanır.
 */
public interface Matches {

    /** Şu an yolda olan sürücüler; uygun olmayanlar da nedeniyle birlikte listede. */
    List<RouteMatchResponseDTO> find(User passenger, RouteMatchRequestDTO request);

    /** Tek bir sefer için aynı hesap; talep oluştururken arama ile aynı sonucu verir. */
    RouteMatchResponseDTO check(RouteOffer route, TripSession trip, RideRequestCreateRequestDTO request, int requestedSeats);

    /** Yolcu tam bu noktada binebilir mi? Yasaksa nedeni de döner. */
    OwnStop checkOwnStop(User passenger, Long routeOfferId, Double latitude, Double longitude);

    /** Yolcunun önerdiği durağı kaydeder ve yakından geçen sürücülere haber verir. */
    VirtualStopResponseDTO suggestStop(User passenger, StopSuggestionRequestDTO request);
}
