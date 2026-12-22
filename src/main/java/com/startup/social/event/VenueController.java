package com.startup.social.event;

import jakarta.validation.Valid;

import com.startup.social.dto.VenueCreateRequestDTO;
import com.startup.social.dto.VenueResponseDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/venues")
class VenueController {

    private final Venues venues;

    VenueController(Venues venues) {
        this.venues = venues;
    }

    @PostMapping
    public ResponseEntity<VenueResponseDTO> create(@RequestBody @Valid VenueCreateRequestDTO request) {
        return ResponseEntity.ok(venues.create(request));
    }

    @GetMapping
    public ResponseEntity<List<VenueResponseDTO>> getAll() {
        return ResponseEntity.ok(venues.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<VenueResponseDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(venues.get(id));
    }
}
