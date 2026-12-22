package com.startup.social.transport.pairing;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface UserBlockRepository extends JpaRepository<UserBlock, Long> {

    Optional<UserBlock> findByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    Optional<UserBlock> findByIdAndBlockerId(Long id, Long blockerId);

    @EntityGraph(attributePaths = "blocked")
    List<UserBlock> findAllByBlockerIdOrderByCreatedAtDesc(Long blockerId);

    @Query("select case when b.blocker.id = :userId then b.blocked.id else b.blocker.id end from UserBlock b "
            + "where b.blocker.id = :userId or b.blocked.id = :userId")
    List<Long> blockedWith(@Param("userId") Long userId);

    @Modifying
    @Query("delete from UserBlock b where b.blocker.id = :userId or b.blocked.id = :userId")
    void deleteAllOf(@Param("userId") Long userId);
}
