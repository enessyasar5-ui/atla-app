package com.startup.social.event;

import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.EnumParam;

import com.startup.social.dto.EventCreateRequestDTO;
import com.startup.social.dto.EventPackageDTO;
import com.startup.social.dto.EventResponseDTO;
import com.startup.social.dto.EventStageDTO;
import com.startup.social.entity.Company;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPackage;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.EventStage;
import com.startup.social.entity.EventType;
import com.startup.social.entity.EventVisibility;
import com.startup.social.entity.ReservationStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.Venue;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.ReservationRepository;
import com.startup.social.repository.VenueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
class EventService implements Events {

    private final EventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final CompanyRepository companyRepository;
    private final CompanyMembershipRepository companyMembershipRepository;
    private final ReservationRepository reservationRepository;

    EventService(EventRepository eventRepository,
                        VenueRepository venueRepository,
                        CompanyRepository companyRepository,
                        CompanyMembershipRepository companyMembershipRepository,
                        ReservationRepository reservationRepository) {
        this.eventRepository = eventRepository;
        this.venueRepository = venueRepository;
        this.companyRepository = companyRepository;
        this.companyMembershipRepository = companyMembershipRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional
    @Override
    public EventResponseDTO create(EventCreateRequestDTO request, User creator) {
        Event event = new Event();
        event.setTitle(request.getTitle());
        event.setDescription(request.getDescription());
        event.setEventDate(request.getEventDate());
        event.setCapacity(request.getCapacity());
        event.setPrepaidAmount(request.getPrepaidAmount());
        event.setContext(EnumParam.parse(ContextType.class, request.getContext(), "context"));
        event.setVisibility(EnumParam.parse(EventVisibility.class, request.getVisibility(), "visibility"));
        event.setPaymentMode(EnumParam.parse(EventPaymentMode.class, request.getPaymentMode(), "paymentMode"));

        if (request.getVenueId() != null) {
            Venue venue = venueRepository.findById(request.getVenueId())
                    .orElseThrow(() -> new NotFoundException("Venue not found with id: " + request.getVenueId()));
            event.setVenue(venue);
        }

        if (request.getCompanyId() != null) {
            Company company = companyRepository.findById(request.getCompanyId())
                    .orElseThrow(() -> new NotFoundException("Company not found with id: " + request.getCompanyId()));
            event.setCompany(company);
        } else if (event.getContext() == ContextType.COMPANY) {
            CompanyMembership membership = companyMembershipRepository.findFirstByUserIdAndActiveTrue(creator.getId())
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company event creation requires an active company membership"));
            event.setCompany(membership.getCompany());
        }

        Event savedEvent = eventRepository.save(event);
        return convertToDTO(savedEvent);
    }

    @Transactional(readOnly = true)
    @Override
    public EventResponseDTO get(Long id, User user) {
        Event event = find(id);
        validateVisibility(user, event);
        return convertToDTO(event);
    }

    @Transactional(readOnly = true)
    @Override
    public List<EventResponseDTO> list(ContextType context, User user) {
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());

        return eventRepository.findAllByOrderByEventDateAsc().stream()
                .filter(event -> event.getContext() == context)
                .filter(event -> {
                    if (context == ContextType.COMPANY) {
                        return membership.isPresent()
                                && event.getCompany() != null
                                && event.getCompany().getId().equals(membership.get().getCompany().getId());
                    }
                    return true;
                })
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public Event find(Long id) {
        return eventRepository.findById(id).orElseThrow(() -> new NotFoundException("Event not found with id: " + id));
    }

    private void validateVisibility(User user, Event event) {
        if (event.getContext() != ContextType.COMPANY) {
            return;
        }

        CompanyMembership membership = companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId())
                .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company event access requires an active company membership"));

        if (event.getCompany() == null || !event.getCompany().getId().equals(membership.getCompany().getId())) {
            throw new ForbiddenException("OTHER_COMPANY", "This event belongs to a different company");
        }
    }

    private EventResponseDTO convertToDTO(Event event) {
        EventResponseDTO dto = new EventResponseDTO();
        dto.setId(event.getId());
        dto.setTitle(event.getTitle());
        dto.setDescription(event.getDescription());
        dto.setEventDate(event.getEventDate());
        dto.setCapacity(event.getCapacity());
        dto.setPrepaidAmount(event.getPrepaidAmount());
        if (event.getVenue() != null) {
            dto.setVenueId(event.getVenue().getId());
            dto.setVenueName(event.getVenue().getName());
        }
        if (event.getCompany() != null) {
            dto.setCompanyId(event.getCompany().getId());
            dto.setCompanyName(event.getCompany().getName());
        }
        dto.setContext(event.getContext().name());
        dto.setVisibility(event.getVisibility().name());
        dto.setPaymentMode(event.getPaymentMode().name());
        dto.setType((event.getType() != null ? event.getType() : EventType.OTHER).name());

        int reservedCount = (int) reservationRepository.countByEvent_IdAndStatusIn(event.getId(), ReservationStatus.TAKES_A_PLACE);
        dto.setReservedCount(reservedCount);
        dto.setRemainingCapacity(Math.max(event.getCapacity() - reservedCount, 0));

        dto.setPackages(event.getPackages().stream()
                .map(EventService::toPackageDTO)
                .collect(Collectors.toList()));

        dto.setChainLabel(event.getChainLabel());
        dto.setStages(event.getStages().stream()
                .map(EventService::toStageDTO)
                .collect(Collectors.toList()));
        return dto;
    }

    private static EventPackageDTO toPackageDTO(EventPackage eventPackage) {
        EventPackageDTO dto = new EventPackageDTO();
        dto.setId(eventPackage.getId());
        dto.setName(eventPackage.getName());
        dto.setDescription(eventPackage.getDescription());
        dto.setPrice(eventPackage.getPrice());
        dto.setRecommended(eventPackage.isRecommended());
        return dto;
    }

    private static EventStageDTO toStageDTO(EventStage stage) {
        EventStageDTO dto = new EventStageDTO();
        dto.setId(String.valueOf(stage.getId()));
        dto.setTitle(stage.getTitle());
        dto.setVenue(stage.getVenue());
        dto.setNote(stage.getNote());
        dto.setTransfer(stage.getTransfer());
        dto.setStartTime(stage.getStartTime() != null ? stage.getStartTime().toString() : null);
        dto.setEndTime(stage.getEndTime() != null ? stage.getEndTime().toString() : null);
        return dto;
    }
}
