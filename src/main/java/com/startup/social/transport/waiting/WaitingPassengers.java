package com.startup.social.transport.waiting;

import com.startup.social.dto.PassengerIntentRequestDTO;
import com.startup.social.dto.PassengerIntentResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;

import java.util.List;
import java.util.Optional;

/**
 * Yolda bekleyen yolcular: "şuradan şuraya gidiyorum, geçen olursa alsın". passenger_intents tablosunun sahibi.
 */
public interface WaitingPassengers {

    /** Kabul edilen yolcu ve yolculuğun uçları. */
    record Claim(User passenger, Long routeOfferId, double pickupLatitude, double pickupLongitude,
                 double dropoffLatitude, double dropoffLongitude) {
    }

    /** İsteği açar ve yolu üstündeki sürücülere haber verir. Önceki isteğini kapatır: kişinin tek isteği olur. */
    PassengerIntentResponseDTO ask(User passenger, PassengerIntentRequestDTO request);

    /** Yolcunun hâlâ bekleyen isteği. */
    Optional<PassengerIntentResponseDTO> mine(User passenger);

    void cancel(User passenger, Long id);

    /**
     * Sürücü bekleyen yolcuyu alır; bir daha kimse alamaz. Çağıranın işlemi (transaction) içinde çalışır:
     * yolculuk talebi oluşturulamazsa yolcu beklemede kalır (bkz. RideRequests.acceptWaiting).
     */
    Claim claim(User driver, Long id);

    /** Sefer başladı: yolu üstünde bekleyenleri sürücüye bildirir. */
    void tripStarted(TripSession trip);

    /** Sürücü yol seçerken: bu yolun üstünde kaç kişi bekliyor. */
    int countAlong(ContextType context, List<RouteGeometryPointDTO> path);

    /** Sürücünün yolcu haberlerini dinlediği WebSocket kanalı; kimin dinleyebileceğini TopicSubscriptionGuard denetler. */
    Optional<String> driverTopic(RouteOffer route);
}
