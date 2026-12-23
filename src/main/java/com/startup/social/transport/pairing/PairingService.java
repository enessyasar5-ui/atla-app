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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
class PairingService implements Pairing {

    private static final String BLOCK = "user-block";
    private static final String REPEAT = "repeat-limit";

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
        User blocker = accounts.lock(user.getId()); // düğmeye iki kez basmak tek engel açar
        return blocks.findByBlocker_IdAndBlocked_Id(blocker.getId(), other.getId())
                .map(PairingService::view)
                .orElseGet(() -> {
                    UserBlock block = new UserBlock();
                    block.setBlocker(blocker);
                    block.setBlocked(other);
                    block.setCreatedAt(LocalDateTime.now());
                    return view(blocks.save(block));
                });
    }

    /** Başkasının engeli yokmuş gibi yanıtlanır: kimse engellendiğini buradan öğrenmesin. */
    @Override
    @Transactional
    public void unblock(User user, Long blockId) {
        features.require(BLOCK);
        blocks.delete(blocks.findByIdAndBlocker_Id(blockId, user.getId())
                .orElseThrow(() -> new NotFoundException("Block not found")));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlockedPerson> blockedBy(User user) {
        features.require(BLOCK);
        return blocks.findAllByBlocker_IdOrderByCreatedAtDescIdDesc(user.getId()).stream().map(PairingService::view).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Fit between(Long passengerId, Long driverId) {
        return withDrivers(passengerId, List.of(driverId)).get(driverId);
    }

    /** Sorulan her sürücü için bir yanıt vardır. */
    @Override
    @Transactional(readOnly = true)
    public Map<Long, Fit> withDrivers(Long passengerId, Collection<Long> driverIds) {
        Set<Long> blocked = blockedWith(passengerId);
        Map<Long, Integer> together = features.isEnabled(REPEAT)
                ? rides.completedWithDrivers(passengerId, LocalDateTime.now().minusDays(days)) : Map.of();
        Map<Long, Fit> fits = new HashMap<>();
        for (Long driverId : driverIds) {
            fits.put(driverId, blocked.contains(driverId) ? Fit.BLOCKED : repeated(together.getOrDefault(driverId, 0)));
        }
        return fits;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> blockedWith(Long userId) {
        if (!features.isEnabled(BLOCK)) {
            return Set.of();
        }
        Set<Long> people = new HashSet<>(blocks.blockedBy(userId));
        people.addAll(blocks.blockersOf(userId));
        return people;
    }

    private Fit repeated(int ridesTogether) {
        if (ridesTogether > stopAfter) {
            return Fit.TOO_OFTEN;
        }
        return ridesTogether > oftenAfter ? Fit.OFTEN : Fit.OK;
    }

    private static BlockedPerson view(UserBlock block) {
        return new BlockedPerson(block.getId(), firstName(block.getBlocked().getFullName()), block.getCreatedAt());
    }

    private static String firstName(String fullName) {
        return fullName == null ? "" : fullName.trim().split("\\s+")[0];
    }
}
