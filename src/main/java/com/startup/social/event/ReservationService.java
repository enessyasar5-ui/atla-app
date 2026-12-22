package com.startup.social.event;

import com.startup.social.dto.PaymentInitResponseDTO;
import com.startup.social.entity.PaymentTransaction;
import org.springframework.beans.factory.annotation.Value;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.ConflictException;

import com.startup.social.dto.ReservationResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPackage;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.Reservation;
import com.startup.social.entity.ReservationStatus;
import com.startup.social.entity.User;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
class ReservationService implements Reservations {

    private final ReservationRepository reservationRepository;
    private final EventRepository eventRepository;
    private final CompanyMembershipRepository companyMembershipRepository;
    private final ReservationPayments payments;
    private final UnpaidReservations unpaid;
    /** Etkinliğe bu kadar saatten fazla varken iptal: tam iade; daha az: iade yok. */
    private final int freeCancelHours;

    ReservationService(ReservationRepository reservationRepository,
                       EventRepository eventRepository,
                       CompanyMembershipRepository companyMembershipRepository,
                       ReservationPayments payments,
                       UnpaidReservations unpaid,
                       @Value("${app.reservations.free-cancel-hours:24}") int freeCancelHours) {
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.companyMembershipRepository = companyMembershipRepository;
        this.payments = payments;
        this.unpaid = unpaid;
        this.freeCancelHours = freeCancelHours;
    }

    /** Aracıyla gelip yolcu taşıyacak katılımcıya uygulanan indirim oranı (en az 3 katılımcı taahhüdü karşılığı). */
    private static final BigDecimal DRIVER_DISCOUNT_RATE = new BigDecimal("0.50");

    @Transactional
    @Override
    public ReservationResponseDTO reserve(User user, Long eventId, Long packageId, boolean arrivalByCar) {
        // Kilitli okuma: kapasite sayimi ile kayit arasinda baska rezervasyon araya giremez.
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found with id: " + eventId));

        validateCompanyAccess(user, event);

        if (event.getEventDate().isBefore(LocalDateTime.now())) {
            throw new ConflictException("EVENT_PAST", "Cannot reserve: Event date has already passed for event id: " + eventId);
        }

        unpaid.releaseFor(eventId);
        if (reservationRepository.countByEvent_IdAndStatusIn(eventId, ReservationStatus.TAKES_A_PLACE) >= event.getCapacity()) {
            throw new ConflictException("EVENT_FULL", "Cannot reserve: Event capacity is full for event id: " + eventId);
        }
        if (reservationRepository.existsByEvent_IdAndUser_IdAndStatusIn(eventId, user.getId(), ReservationStatus.TAKES_A_PLACE)) {
            throw new ConflictException("ALREADY_RESERVED", "User already has an active reservation for this event");
        }

        boolean userPaid = event.getPaymentMode() == EventPaymentMode.USER_PAID;

        // Paket çözümü: etkinliğin paketi varsa ve kullanıcı ödüyorsa paket seçimi zorunlu.
        // Paket fiyatı tutarı belirler; paket yoksa eski davranış (prepaidAmount) korunur.
        EventPackage selectedPackage = null;
        if (packageId != null) {
            selectedPackage = event.getPackages().stream()
                    .filter(pkg -> pkg.getId().equals(packageId))
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException(
                            "Package not found for this event with id: " + packageId));
        } else if (userPaid && !event.getPackages().isEmpty()) {
            throw new BadRequestException("PACKAGE_REQUIRED", "A package must be selected for this event");
        }

        BigDecimal amountToPay;
        if (!userPaid) {
            amountToPay = BigDecimal.ZERO;
        } else if (selectedPackage != null) {
            amountToPay = selectedPackage.getPrice();
        } else {
            amountToPay = event.getPrepaidAmount();
        }

        // Araçla katılım teşviki: ücretli etkinlikte seçilen paketin %50'si.
        if (arrivalByCar && userPaid) {
            amountToPay = amountToPay.multiply(DRIVER_DISCOUNT_RATE)
                    .setScale(2, java.math.RoundingMode.HALF_UP);
        }

        Reservation reservation = new Reservation();
        reservation.setUser(user);
        reservation.setEvent(event);
        reservation.setSelectedPackage(selectedPackage);
        reservation.setArrivalByCar(arrivalByCar);
        reservation.setStatus(userPaid
                ? ReservationStatus.AWAITING_PAYMENT
                : ReservationStatus.CONFIRMED);
        reservation.setCreatedAt(LocalDateTime.now());
        reservation.setUpdatedAt(LocalDateTime.now());
        reservation.setAmountToPay(amountToPay);

        Reservation savedReservation = reservationRepository.save(reservation);
        return convertToDTO(savedReservation);
    }

    /**
     * Rezervasyon iptali (özellik: reservation-cancel). Yer geri açılır (kapasite sayımı iptali saymaz).
     * Ödenmişse ve etkinliğe {@code freeCancelHours}'tan fazla varsa tam iade; değilse iade yok.
     */
    @Transactional
    @Override
    public ReservationResponseDTO cancel(User user, Long id) {
        // Kilit sırası ödeme bildirimiyle aynı: önce ödeme, sonra rezervasyon. Ters sıra kilitlenir.
        Optional<PaymentTransaction> payment = payments.lockFor(id);
        Reservation reservation = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Reservation not found with id: " + id));
        if (!reservation.getUser().getId().equals(user.getId())) {
            throw new NotFoundException("Reservation not found with id: " + id);
        }
        if (!ReservationStatus.TAKES_A_PLACE.contains(reservation.getStatus())) {
            throw new ConflictException("NOT_CANCELLABLE", "Bu rezervasyon iptal edilemez");
        }
        if (reservation.getEvent().getEventDate().isBefore(LocalDateTime.now())) {
            throw new ConflictException("EVENT_PAST", "Geçmiş etkinliğin rezervasyonu iptal edilemez");
        }
        ReservationPayments.Refund refund = isFreeCancellation(reservation) ? payments.refund(payment) : ReservationPayments.Refund.NONE;
        reservation.setStatus(ReservationStatus.CANCELLED);
        ReservationResponseDTO dto = convertToDTO(reservationRepository.save(reservation));
        dto.setRefundedAmount(refund.sent());
        dto.setPendingRefundAmount(refund.waiting());
        return dto;
    }

    @Override
    @Transactional
    public PaymentInitResponseDTO startCheckout(User user, Long id) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Reservation not found with id: " + id));
        if (!reservation.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException("You can only initialize payment for your own reservation");
        }
        if (reservation.getStatus() == ReservationStatus.EXPIRED || unpaid.overdue(reservation)) {
            throw new ConflictException("RESERVATION_EXPIRED", "Ödeme süresi doldu, yeniden yer ayırabilirsin");
        }
        if (reservation.getStatus() != ReservationStatus.AWAITING_PAYMENT) {
            throw new ConflictException("This reservation does not require payment");
        }
        return payments.start(reservation);
    }

    private boolean isFreeCancellation(Reservation reservation) {
        return reservation.getEvent().getEventDate().isAfter(LocalDateTime.now().plusHours(freeCancelHours));
    }

    @Transactional(readOnly = true)
    @Override
    public ReservationResponseDTO get(User user, Long id) {
        Reservation reservation = reservationRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("Reservation not found with id: " + id));
        return convertToDTO(reservation);
    }

    @Transactional(readOnly = true)
    @Override
    public List<ReservationResponseDTO> list(User user) {
        List<Reservation> reservations = reservationRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId());
        return reservations.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }


    private ReservationResponseDTO convertToDTO(Reservation reservation) {
        ReservationResponseDTO dto = new ReservationResponseDTO();
        dto.setId(reservation.getId());
        dto.setEventId(reservation.getEvent() == null ? null : reservation.getEvent().getId());
        dto.setFreeCancellation(reservation.getEvent() != null && reservation.getEvent().getEventDate() != null
                && isFreeCancellation(reservation));
        dto.setStatus(reservation.getStatus().name());
        dto.setCreatedAt(reservation.getCreatedAt());
        dto.setUserName(reservation.getUser().getFullName());
        dto.setEventTitle(reservation.getEvent().getTitle());
        dto.setVenueName(reservation.getEvent().getVenue() != null
                ? reservation.getEvent().getVenue().getName()
                : reservation.getEvent().getCompany() != null
                ? reservation.getEvent().getCompany().getName()
                : "Platform");
        dto.setPaymentRequired(reservation.getStatus() == ReservationStatus.AWAITING_PAYMENT);
        dto.setAmountToPay(reservation.getAmountToPay());
        dto.setPayUntil(reservation.getStatus() == ReservationStatus.AWAITING_PAYMENT ? unpaid.payUntil(reservation) : null);
        dto.setArrivalByCar(reservation.isArrivalByCar());
        if (reservation.getSelectedPackage() != null) {
            dto.setPackageId(reservation.getSelectedPackage().getId());
            dto.setPackageName(reservation.getSelectedPackage().getName());
        }
        return dto;
    }

    private void validateCompanyAccess(User user, Event event) {
        if (event.getContext() == ContextType.INDIVIDUAL) {
            return;
        }

        CompanyMembership membership = companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId())
                .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company event reservation requires an active company membership"));

        if (event.getCompany() == null || !event.getCompany().getId().equals(membership.getCompany().getId())) {
            throw new ForbiddenException("OTHER_COMPANY", "This company event belongs to a different company");
        }
    }
}
