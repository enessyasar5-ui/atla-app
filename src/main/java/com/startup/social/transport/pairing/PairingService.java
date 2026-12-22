package com.startup.social.transport.pairing;

import com.startup.social.account.Accounts;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.User;
import com.startup.social.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
class PairingService implements Pairing {

    private static final String BLOCK = "user-block";
    private static final String REPEAT_LIMIT = "repeat-limit";

    private final UserBlockRepository blocks;
    private final SharedRides rides;
    private final Accounts accounts;
    private final FeatureFlags features;
    private final int days;
    private final int oftenAfter;
    private final int stopAfter;

    PairingService(UserBlockRepository blocks, SharedRides rides, Accounts accounts, FeatureFlags features,
                   @Value("${app.pairing.days:14}") int days,
                   @Value("${app.pairing.often-after:3}") int oftenAfter,
                   @Value("${app.pairing.stop-after:5}") int stopAfter) {
        this.blocks = blocks;
        this.rides = rides;
        this.accounts = accounts;
        this.features = features;
        this.days = days;
        this.oftenAfter = oftenAfter;
        this.stopAfter = stopAfter;
    }

    @Override
    @Transactional
    public BlockedPerson block(User user, Long rideRequestId) {
        features.require(BLOCK);
        User other = rides.otherPerson(user.getId(), rideRequestId)
                .orElseThrow(() -> new NotFoundException("Ride request not found"));
        accounts.lock(user.getId()); // iki kez basılırsa ikinci istek ilkini görsün
        return view(blocks.findByBlockerIdAndBlockedId(user.getId(), other.getId()).orElseGet(() -> {
            UserBlock block = new UserBlock();
            block.setBlocker(user);
            block.setBlocked(other);
            block.setCreatedAt(LocalDateTime.now());
            return blocks.save(block);
        }));
    }

    @Override
    @Transactional
    public void unblock(User user, Long blockId) {
        blocks.delete(blocks.findByIdAndBlockerId(blockId, user.getId())
                .orElseThrow(() -> new NotFoundException("Block not found")));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlockedPerson> blockedBy(User user) {
        return blocks.findAllByBlockerIdOrderByCreatedAtDesc(user.getId()).stream().map(PairingService::view).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Fit between(Long passengerId, Long driverId) {
        return withDrivers(passengerId, List.of(driverId)).get(driverId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Fit> withDrivers(Long passengerId, Collection<Long> driverIds) {
        if (driverIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> blocked = blockedWith(passengerId);
        Map<Long, Integer> together = features.isEnabled(REPEAT_LIMIT)
                ? rides.completedWithDrivers(passengerId, LocalDateTime.now().minusDays(days))
                : Map.of();
        Map<Long, Fit> fits = new HashMap<>();
        for (Long driverId : driverIds) {
            int count = together.getOrDefault(driverId, 0);
            fits.put(driverId, blocked.contains(driverId) ? Fit.BLOCKED
                    : count > stopAfter ? Fit.TOO_OFTEN
                    : count > oftenAfter ? Fit.OFTEN : Fit.OK);
        }
        return fits;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> blockedWith(Long userId) {
        return features.isEnabled(BLOCK) ? Set.copyOf(blocks.blockedWith(userId)) : Set.of();
    }

    private static BlockedPerson view(UserBlock block) {
        String name = block.getBlocked().getFullName();
        return new BlockedPerson(block.getId(), name == null || name.isBlank() ? "Kullanıcı" : name.trim().split("\\s+")[0], block.getCreatedAt());
    }
}
