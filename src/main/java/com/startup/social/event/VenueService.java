package com.startup.social.event;

import com.startup.social.exception.NotFoundException;

import com.startup.social.dto.VenueCreateRequestDTO;
import com.startup.social.dto.VenueResponseDTO;
import com.startup.social.entity.Venue;
import com.startup.social.repository.VenueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
class VenueService implements Venues {

    private final VenueRepository venueRepository;

    VenueService(VenueRepository venueRepository) {
        this.venueRepository = venueRepository;
    }

    @Transactional
    @Override
    public VenueResponseDTO create(VenueCreateRequestDTO request) {
        Venue venue = new Venue();
        venue.setName(request.getName());
        venue.setAddress(request.getAddress());
        venue.setContactEmail(request.getContactEmail());
        venue.setAcceptsDriverPoints(request.getAcceptsDriverPoints() == null || request.getAcceptsDriverPoints());
        Venue savedVenue = venueRepository.save(venue);
        return convertToDTO(savedVenue);
    }

    @Transactional(readOnly = true)
    @Override
    public VenueResponseDTO get(Long id) {
        return convertToDTO(find(id));
    }

    @Override
    public Venue find(Long id) {
        return venueRepository.findById(id).orElseThrow(() -> new NotFoundException("Venue not found with id: " + id));
    }

    @Transactional(readOnly = true)
    @Override
    public List<VenueResponseDTO> list() {
        return venueRepository.findAll().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    private VenueResponseDTO convertToDTO(Venue venue) {
        VenueResponseDTO dto = new VenueResponseDTO();
        dto.setId(venue.getId());
        dto.setName(venue.getName());
        dto.setAddress(venue.getAddress());
        dto.setContactEmail(venue.getContactEmail());
        dto.setAcceptsDriverPoints(venue.isAcceptsDriverPoints());
        return dto;
    }
}
