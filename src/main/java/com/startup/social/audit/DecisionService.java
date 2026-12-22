package com.startup.social.audit;

import com.startup.social.account.Accounts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
class DecisionService implements Decisions {

    private final DecisionRepository decisions;
    private final Accounts accounts;

    DecisionService(DecisionRepository decisions, Accounts accounts) {
        this.decisions = decisions;
        this.accounts = accounts;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Action action, Long targetId, String outcome) {
        Decision decision = new Decision();
        decision.setAdmin(accounts.current());
        decision.setAction(action);
        decision.setTargetId(targetId);
        decision.setOutcome(outcome == null || outcome.length() <= 200 ? outcome : outcome.substring(0, 200));
        decision.setCreatedAt(LocalDateTime.now());
        decisions.save(decision);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DecisionView> latest() {
        return decisions.findTop100ByOrderByCreatedAtDescIdDesc().stream()
                .map(decision -> new DecisionView(decision.getId(), decision.getAdmin().getFullName(), decision.getAction().name(),
                        decision.getTargetId(), decision.getOutcome(), decision.getCreatedAt()))
                .toList();
    }
}
