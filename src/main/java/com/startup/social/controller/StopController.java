package com.startup.social.controller;

import com.startup.social.exception.EnumParam;

import jakarta.validation.Valid;

import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.transport.match.Matches;
import com.startup.social.transport.stop.Stops;
import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/stops")
public class StopController {

    private final Stops stops;
    private final Matches matches;
    private final Accounts accounts;

    public StopController(Stops stops, Matches matches, Accounts accounts) {
        this.stops = stops;
        this.matches = matches;
        this.accounts = accounts;
    }

    @GetMapping
    public ResponseEntity<List<VirtualStopResponseDTO>> getStops(@RequestParam(defaultValue = "INDIVIDUAL") String context) {
        ContextType contextType = EnumParam.parse(ContextType.class, context, "context");
        return ResponseEntity.ok(stops.list(contextType, accounts.current()));
    }

    @PostMapping("/suggestions")
    public ResponseEntity<VirtualStopResponseDTO> suggestStop(@RequestBody @Valid StopSuggestionRequestDTO request) {
        return ResponseEntity.ok(matches.suggestStop(accounts.current(), request));
    }
}
