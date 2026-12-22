package com.startup.social.notice;

import com.startup.social.entity.User;
import com.startup.social.feature.push.PushService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
class NoticeService implements Notices {

    private final NoticeRepository notices;
    private final PushService pushes;

    NoticeService(NoticeRepository notices, PushService pushes) {
        this.notices = notices;
        this.pushes = pushes;
    }

    @Override
    @Transactional
    public void send(User user, Kind kind) {
        Notice notice = new Notice();
        notice.setUser(user);
        notice.setKind(kind);
        notice.setCreatedAt(LocalDateTime.now());
        notices.save(notice);
        pushes.notifyUser(user.getId(), kind.title, kind.body, "/profile", "notice-" + kind);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NoticeView> latest(User user) {
        return notices.findTop20ByUserIdOrderByCreatedAtDescIdDesc(user.getId()).stream()
                .map(notice -> new NoticeView(notice.getId(), notice.getKind().name(), notice.getKind().title, notice.getKind().body,
                        notice.getCreatedAt(), notice.getReadAt() != null))
                .toList();
    }

    @Override
    @Transactional
    public void markAllRead(User user) {
        notices.markAllRead(user.getId(), LocalDateTime.now());
    }

    @Override
    @Transactional
    public void forget(Long userId) {
        notices.deleteAllOf(userId);
    }
}
