package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.VirtualStop;
import com.startup.social.transport.road.NoStopRange;

import java.util.List;
import java.util.Set;

/**
 * Rota ilanının, üzerindeki yolcular hakkında bilmesi gerekenler. Bunu talep modülü sağlar;
 * böylece ilan modülü talep modülünü tanımaz (bağımlılık tek yönlü kalır).
 */
public interface RouteBookings {

    /** Onaylı bir yolcunun biniş durağı ve rotanın başından uzaklığı. */
    record ApprovedPickup(VirtualStop stop, Integer offsetMeters, boolean chosenByPassenger) {
    }

    /** Bekleyen ve onaylı taleplerin tuttuğu koltuk. */
    int bookedSeats(Long routeOfferId);

    /** Onaylı yolcuların biniş durakları, yol sırasıyla. */
    List<ApprovedPickup> approvedPickups(Long routeOfferId);

    /** Bu kişinin onaylı yolcusu olduğu rotalar: tam kalkış yerini görebilir. */
    Set<Long> approvedRoutes(Long passengerId);

    /** Rota yeniden çizildi: onaylı yolcuların mesafeleri yeni yola göre güncellensin. */
    void routeRedrawn(Long routeOfferId, List<RouteGeometryPointDTO> path, List<NoStopRange> noStopRanges);

    /** Sefer bitti: onaylılar tamamlanır (puan), bekleyenler iptal olur. */
    void closeAll(Long routeOfferId);
}
