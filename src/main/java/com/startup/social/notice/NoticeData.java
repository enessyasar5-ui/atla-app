package com.startup.social.notice;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class NoticeData implements PersonalData {

    private final NoticeRepository notices;

    NoticeData(NoticeRepository notices) {
        this.notices = notices;
    }

    @Override
    public String name() {
        return "notices";
    }

    @Override
    public Object export(Long userId) {
        return notices.findAllByUserId(userId).stream()
                .map(notice -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("createdAt", notice.getCreatedAt());
                    row.put("kind", notice.getKind().name());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        notices.deleteAll(notices.findAllByUserId(userId));
    }
}
