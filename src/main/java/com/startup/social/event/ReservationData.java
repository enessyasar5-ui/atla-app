package com.startup.social.event;

import com.startup.social.account.PersonalData;
import com.startup.social.repository.ReservationRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class ReservationData implements PersonalData {

    private final ReservationRepository reservations;

    ReservationData(ReservationRepository reservations) {
        this.reservations = reservations;
    }

    @Override
    public String name() {
        return "reservations";
    }

    @Override
    public Object export(Long userId) {
        return reservations.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(reservation -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", reservation.getId());
                    row.put("event", reservation.getEvent().getTitle());
                    row.put("status", reservation.getStatus().name());
                    row.put("amount", reservation.getAmountToPay());
                    row.put("createdAt", reservation.getCreatedAt());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        // Ödeme kaydı yasal süre boyunca saklanır; adı ve e-postası silinmiş hesaba bağlı kalır.
    }
}
