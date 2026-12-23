package com.startup.social.transport.offer;

import com.startup.social.dto.RouteCandidateRequestDTO;
import com.startup.social.dto.RouteCandidateResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.RouteOfferRequestDTO;
import com.startup.social.dto.RouteOfferResponseDTO;
import com.startup.social.dto.RoutePreviewRequestDTO;
import com.startup.social.dto.RoutePreviewResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.User;
import com.startup.social.transport.road.NoStopRange;

import java.util.List;
import java.util.Optional;

/**
 * Rota ilanları: sürücünün gideceği yol, koltuk sayısı ve yolun çizgisi.
 * route_offers tablosunun sahibi. Diğer modüller ilana yalnızca buradan ulaşır.
 */
public interface RouteOffers {

    List<RouteOfferResponseDTO> list(ContextType context, User user, boolean activeOnly);

    List<RouteOfferResponseDTO> mine(User driver);

    /** Bu etkinliğe giden, yaklaşan ya da şu an aktif sürüşler (yalnızca onaylı sürücüler, kullanıcının görebildikleri). */
    List<EventRide> toEvent(User user, Long eventId);

    RoutePreviewResponseDTO preview(User driver, RoutePreviewRequestDTO request);

    List<RouteCandidateResponseDTO> candidates(User driver, RouteCandidateRequestDTO request);

    RouteOfferResponseDTO create(User driver, RouteOfferRequestDTO request);

    RouteOfferResponseDTO changeSeats(User driver, Long routeOfferId, int availableSeats);

    // --- diğer ulaşım modülleri için

    /** Henüz kabul edilmemiş yolcunun gördüğü hâl: sürücünün evi yerine semti. Arama ve durak seçimi bununla hesaplanır. */
    RouteView viewForOthers(RouteOffer route);

    /** {@link #viewForOthers} içindeki iki uç; yolun çizgisi gerekmeyen yerler için. */
    RouteView.Ends publicEnds(RouteOffer route);

    RouteOffer find(Long routeOfferId);

    /**
     * İlanı kilitleyerek okur. Bir rotadaki her değişiklik (talep, onay, biniş, sefer) önce bunu çağırır;
     * böylece aynı anda gelen istekler sıraya girer.
     */
    RouteOffer lock(Long routeOfferId);

    boolean visibleTo(RouteOffer route, ContextType context, Optional<CompanyMembership> membership);

    /** Yolun çizgisi yoksa hesaplar, onaylı yolculara uymuyorsa yeniden çizer. */
    void ensurePath(RouteOffer route);

    /** Onaylı yolcular değişti: yolu onların duraklarından geçecek şekilde yeniden çizer. */
    void redraw(RouteOffer route);

    List<RouteGeometryPointDTO> path(RouteOffer route);

    /** {@link #path} gibi, ama çizgi yoksa hesaplayıp saklar. */
    List<RouteGeometryPointDTO> pathForMatching(RouteOffer route);

    /** Yolun durulamayan parçaları (otoyol, köprü, hızlı yol...). */
    List<NoStopRange> noStopRanges(RouteOffer route);
}
