package com.startup.social.notice;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

interface NoticeRepository extends JpaRepository<Notice, Long> {

    List<Notice> findTop20ByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    @Modifying
    @Query("update Notice n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    void markAllRead(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from Notice n where n.user.id = :userId")
    void deleteAllOf(@Param("userId") Long userId);
}
