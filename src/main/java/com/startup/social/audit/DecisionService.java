package com.startup.social.audit;

import com.startup.social.entity.User;
import com.startup.social.exception.UnauthorizedException;
import com.startup.social.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
class DecisionService implements Decisions {

    private final DecisionRepository decisions;
    private final UserRepository users;

    DecisionService(DecisionRepository decisions, UserRepository users) {
        this.decisions = decisions;
        this.users = users;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Action action, Long targetId, String outcome) {
        Decision decision = new Decision();
        decision.setAdmin(currentAdmin());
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

    private User currentAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? noAdmin() : users.findByEmail(authentication.getName()).orElseGet(DecisionService::noAdmin);
    }

    private static User noAdmin() {
        throw new UnauthorizedException("Karar veren yönetici bulunamadı");
    }
}
