package com.startup.social.account;

import com.startup.social.entity.User;
import com.startup.social.exception.NotFoundException;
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
class AccountService implements Accounts {

    private final UserRepository users;

    AccountService(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public User current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            throw new UnauthorizedException("Authenticated user not found");
        }
        return users.findDetailedByEmail(authentication.getName()).orElseThrow(() -> new NotFoundException("User not found"));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public User lock(Long userId) {
        return users.findByIdForUpdate(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void addNoShow(Long userId) {
        users.addNoShow(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> askedForDeletionBefore(LocalDateTime cutoff) {
        return users.findAllByDeletionRequestedAtBefore(cutoff).stream().map(User::getId).toList();
    }
}
