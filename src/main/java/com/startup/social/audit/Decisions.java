package com.startup.social.audit;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Hangi yönetici neye, ne zaman karar verdi. Yalnızca eklenir: değiştiren ya da silen bir yol bilerek yoktur.
 * admin_decisions tablosunun sahibi.
 */
public interface Decisions {

    enum Action {
        DRIVER_STATUS, REPORT, STOP_OBJECTION, STOP_HAZARD,
        COMPANY_CREATED, INVITE_CREATED, INVITE_REVOKED, MEMBER_REMOVED
    }

    record DecisionView(Long id, String adminName, String action, Long targetId, String outcome, LocalDateTime createdAt) {
    }

    /** Kararla aynı işlemde yazılır: karar kaydedilemezse karar da olmaz. */
    void record(Action action, Long targetId, String outcome);

    /** En yeni 100 karar. */
    List<DecisionView> latest();
}
