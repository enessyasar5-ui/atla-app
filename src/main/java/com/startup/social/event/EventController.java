package com.startup.social.event;

import com.startup.social.exception.EnumParam;

import jakarta.validation.Valid;

import com.startup.social.dto.EventCreateRequestDTO;
import com.startup.social.dto.EventResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/events")
class EventController {

    private final Events events;
    private final UserService userService;

    EventController(Events events, UserService userService) {
        this.events = events;
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<EventResponseDTO> create(@RequestBody @Valid EventCreateRequestDTO request) {
        return ResponseEntity.ok(events.create(request, userService.getCurrentUser()));
    }

    @GetMapping
    public ResponseEntity<List<EventResponseDTO>> getAll(@RequestParam(defaultValue = "INDIVIDUAL") String context) {
        ContextType contextType = EnumParam.parse(ContextType.class, context, "context");
        return ResponseEntity.ok(events.list(contextType, userService.getCurrentUser()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EventResponseDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(events.get(id, userService.getCurrentUser()));
    }
}
