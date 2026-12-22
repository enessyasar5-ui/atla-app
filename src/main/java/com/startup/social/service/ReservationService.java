package com.startup.social.service;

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
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final EventRepository eventRepository;
    private final CompanyMembershipRepository companyMembershipRepository;

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              CompanyMembershipRepository companyMembershipRepository) {
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.companyMembershipRepository = companyMembershipRepository;
    }

    /** Aracıyla gelip yolcu taşıyacak katılımcıya uygulanan indirim oranı (en az 3 katılımcı taahhüdü karşılığı). */
    private static final BigDecimal DRIVER_DISCOUNT_RATE = new BigDecimal("0.50");

    @Transactional
    public ReservationResponseDTO makeReservation(User user, Long eventId, Long packageId, boolean arrivalByCar) {
        // Kilitli okuma: kapasite sayimi ile kayit arasinda baska rezervasyon araya giremez.
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found with id: " + eventId));

        validateCompanyAccess(user, event);

        if (event.getEventDate().isBefore(LocalDateTime.now())) {
            throw new ConflictException("EVENT_PAST", "Cannot reserve: Event date has already passed for event id: " + eventId);
        }

        long currentReservationCount = reservationRepository.findAllByEventId(eventId).stream()
                .filter(existing -> EnumSet.of(
                        ReservationStatus.PENDING,
                        ReservationStatus.APPROVED,
                        ReservationStatus.AWAITING_PAYMENT,
                        ReservationStatus.CONFIRMED
                ).contains(existing.getStatus()))
                .count();

        if (currentReservationCount >= event.getCapacity()) {
            throw new ConflictException("EVENT_FULL", "Cannot reserve: Event capacity is full for event id: " + eventId);
        }

        boolean alreadyReserved = reservationRepository.findAllByEventId(eventId).stream()
                .anyMatch(existing -> existing.getUser().getId().equals(user.getId())
                        && EnumSet.of(
                        ReservationStatus.PENDING,
                        ReservationStatus.APPROVED,
                        ReservationStatus.AWAITING_PAYMENT,
                        ReservationStatus.CONFIRMED
                ).contains(existing.getStatus()));

        if (alreadyReserved) {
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

    /** Etkinliğe bu kadar saatten fazla varken iptal: tam iade; daha az: iade yok. */
    @org.springframework.beans.factory.annotation.Value("${app.reservations.free-cancel-hours:24}")
    private int freeCancelHours = 24;

    private com.startup.social.payment.RefundGateway refundGateway;
    private com.startup.social.repository.PaymentTransactionRepository paymentTransactionRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setRefundSupport(com.startup.social.payment.RefundGateway refundGateway,
                          com.startup.social.repository.PaymentTransactionRepository paymentTransactionRepository) {
        this.refundGateway = refundGateway;
        this.paymentTransactionRepository = paymentTransactionRepository;
    }

    /**
     * Rezervasyon iptali (özellik: reservation-cancel). Yer geri açılır (kapasite sayımı iptali saymaz).
     * Ödenmişse ve etkinliğe {@code freeCancelHours}'tan fazla varsa tam iade; değilse iade yok.
     */
    @Transactional
    public ReservationResponseDTO cancel(User user, Long id) {
        // Kilit sırası ödeme bildirimiyle aynı: önce ödeme, sonra rezervasyon (PaymentService). Ters sıra kilitlenir.
        com.startup.social.entity.PaymentTransaction transaction = paymentTransactionRepository == null ? null
                : paymentTransactionRepository.findByReservationIdForUpdate(id).orElse(null);
        Reservation reservation = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Reservation not found with id: " + id));
        if (!reservation.getUser().getId().equals(user.getId())) {
            throw new NotFoundException("Reservation not found with id: " + id);
        }
        if (!EnumSet.of(ReservationStatus.PENDING, ReservationStatus.APPROVED,
                ReservationStatus.AWAITING_PAYMENT, ReservationStatus.CONFIRMED).contains(reservation.getStatus())) {
            throw new ConflictException("NOT_CANCELLABLE", "Bu rezervasyon iptal edilemez");
        }
        if (reservation.getEvent().getEventDate().isBefore(LocalDateTime.now())) {
            throw new ConflictException("EVENT_PAST", "Geçmiş etkinliğin rezervasyonu iptal edilemez");
        }
        java.math.BigDecimal refunded = java.math.BigDecimal.ZERO;
        java.math.BigDecimal pendingRefund = java.math.BigDecimal.ZERO;
        if (transaction != null && transaction.getStatus() == com.startup.social.entity.PaymentStatus.SUCCEEDED
                && isFreeCancellation(reservation) && refundGateway != null) {
            java.math.BigDecimal amount = transaction.getPaidPrice() == null ? java.math.BigDecimal.ZERO : transaction.getPaidPrice();
            if (refundGateway.refund(transaction, amount)) {
                transaction.setStatus(com.startup.social.entity.PaymentStatus.REFUNDED);
                paymentTransactionRepository.save(transaction);
                refunded = amount;
            } else {
                pendingRefund = amount;
            }
        }
        reservation.setStatus(ReservationStatus.CANCELLED);
        ReservationResponseDTO dto = convertToDTO(reservationRepository.save(reservation));
        dto.setRefundedAmount(refunded);
        dto.setPendingRefundAmount(pendingRefund);
        return dto;
    }

    private boolean isFreeCancellation(Reservation reservation) {
        return reservation.getEvent().getEventDate().isAfter(LocalDateTime.now().plusHours(freeCancelHours));
    }

    @Transactional(readOnly = true)
    public ReservationResponseDTO findById(User user, Long id) {
        Reservation reservation = reservationRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("Reservation not found with id: " + id));
        return convertToDTO(reservation);
    }

    @Transactional(readOnly = true)
    public List<ReservationResponseDTO> findAll(User user) {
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
