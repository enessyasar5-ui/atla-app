package com.startup.social.transport.objection;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Yolcu itiraz eder; /api/admin/** altındaki uçlar yalnızca ROLE_ADMIN (SecurityConfig). */
@RestController
class StopObjectionController {

    record ObjectionRequest(Double latitude, Double longitude, String reason, String note) {
    }

    record ReviewRequest(String status) {
    }

    private final StopObjections objections;
    private final Accounts accounts;

    StopObjectionController(StopObjections objections, Accounts accounts) {
        this.objections = objections;
        this.accounts = accounts;
    }

    @PostMapping("/api/stop-objections")
    ResponseEntity<StopObjections.ObjectionView> object(@RequestBody ObjectionRequest request) {
        return ResponseEntity.ok(objections.object(accounts.current(), request.latitude(), request.longitude(),
                request.reason(), request.note()));
    }

    @GetMapping("/api/admin/stop-objections")
    ResponseEntity<List<StopObjections.ObjectionView>> open() {
        return ResponseEntity.ok(objections.open());
    }

    @PatchMapping("/api/admin/stop-objections/{id}")
    ResponseEntity<StopObjections.ObjectionView> review(@PathVariable Long id, @RequestBody ReviewRequest request) {
        return ResponseEntity.ok(objections.review(id, request.status()));
    }
}
