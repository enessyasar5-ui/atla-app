package com.startup.social.notice;

import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
class NoticeController {

    private final Notices notices;
    private final UserService users;

    NoticeController(Notices notices, UserService users) {
        this.notices = notices;
        this.users = users;
    }

    @GetMapping("/api/notices")
    ResponseEntity<List<Notices.NoticeView>> latest() {
        return ResponseEntity.ok(notices.latest(users.getCurrentUser()));
    }

    @PostMapping("/api/notices/read")
    ResponseEntity<Void> markAllRead() {
        notices.markAllRead(users.getCurrentUser());
        return ResponseEntity.noContent().build();
    }
}
