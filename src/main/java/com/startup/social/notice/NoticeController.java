package com.startup.social.notice;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
class NoticeController {

    private final Notices notices;
    private final Accounts accounts;

    NoticeController(Notices notices, Accounts accounts) {
        this.notices = notices;
        this.accounts = accounts;
    }

    @GetMapping("/api/notices")
    ResponseEntity<List<Notices.NoticeView>> latest() {
        return ResponseEntity.ok(notices.latest(accounts.current()));
    }

    @PostMapping("/api/notices/read")
    ResponseEntity<Void> markAllRead() {
        notices.markAllRead(accounts.current());
        return ResponseEntity.noContent().build();
    }
}
