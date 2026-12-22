package com.startup.social.audit;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** /api/admin/** altında: yalnızca ROLE_ADMIN (SecurityConfig). */
@RestController
class DecisionController {

    private final Decisions decisions;

    DecisionController(Decisions decisions) {
        this.decisions = decisions;
    }

    @GetMapping("/api/admin/decisions")
    ResponseEntity<List<Decisions.DecisionView>> latest() {
        return ResponseEntity.ok(decisions.latest());
    }
}
