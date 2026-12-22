package com.startup.social.event;

import com.startup.social.entity.Reservation;
import com.startup.social.entity.ReservationStatus;
import com.startup.social.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

/**
 * Ödenmeyen yer sonsuza kadar tutulmaz: süre dolunca rezervasyon EXPIRED olur ve yer açılır.
 * Dakikada bir çalışır; ayrıca biri yer ayırırken o etkinlik için hemen bakılır.
 */
@Component
class UnpaidReservations {

    private static final Logger log = LoggerFactory.getLogger(UnpaidReservations.class);

    private final ReservationRepository reservations;
    private final ReservationPayments payments;
    private final TransactionTemplate transaction;
    private final int minutes;

    UnpaidReservations(ReservationRepository reservations, ReservationPayments payments, TransactionTemplate transaction,
                       @Value("${app.reservations.pay-within-minutes:30}") int minutes) {
        this.reservations = reservations;
        this.payments = payments;
        this.transaction = transaction;
        this.minutes = Math.max(1, minutes);
    }

    LocalDateTime payUntil(Reservation reservation) {
        return reservation.getCreatedAt().plusMinutes(minutes);
    }

    boolean overdue(Reservation reservation) {
        return reservation.getStatus() == ReservationStatus.AWAITING_PAYMENT && payUntil(reservation).isBefore(LocalDateTime.now());
    }

    @Scheduled(fixedDelayString = "${app.reservations.expiry-check-ms:60000}")
    void releaseAll() {
        for (Long id : reservations.findUnpaidIdsCreatedBefore(LocalDateTime.now().minusMinutes(minutes))) {
            try {
                transaction.executeWithoutResult(status -> release(id));
            } catch (RuntimeException exception) {
                log.warn("Süresi dolan rezervasyon {} kapatılamadı, bir sonraki turda denenecek", id, exception);
            }
        }
    }

    /** Çağıranın işlemi içinde: bu etkinliğin süresi dolan yerlerini açar. */
    void releaseFor(Long eventId) {
        reservations.findUnpaidIdsOfEventCreatedBefore(eventId, LocalDateTime.now().minusMinutes(minutes)).forEach(this::release);
    }

    private void release(Long id) {
        // Kilit sırası ödeme bildirimiyle aynı: önce ödeme, sonra rezervasyon. Ödeme az önce geldiyse yer kalır.
        payments.lockFor(id);
        reservations.findByIdForUpdate(id)
                .filter(this::overdue)
                .ifPresent(reservation -> reservation.setStatus(ReservationStatus.EXPIRED));
    }
}
