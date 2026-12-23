package com.startup.social.transport.pairing;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface UserBlockRepository extends JpaRepository<UserBlock, Long> {

    Optional<UserBlock> findByBlocker_IdAndBlocked_Id(Long blockerId, Long blockedId);

    Optional<UserBlock> findByIdAndBlocker_Id(Long id, Long blockerId);

    @EntityGraph(attributePaths = "blocked")
    List<UserBlock> findAllByBlocker_IdOrderByCreatedAtDescIdDesc(Long blockerId);

    @Query("select b.blocked.id from UserBlock b where b.blocker.id = :userId")
    List<Long> blockedBy(@Param("userId") Long userId);

    @Query("select b.blocker.id from UserBlock b where b.blocked.id = :userId")
    List<Long> blockersOf(@Param("userId") Long userId);

    List<UserBlock> findAllByBlocker_IdOrBlocked_Id(Long blockerId, Long blockedId);
}
