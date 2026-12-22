package com.startup.social.repository;

import com.startup.social.entity.StopSuggestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;

public interface StopSuggestionRepository extends JpaRepository<StopSuggestion, Long> {
    java.util.List<StopSuggestion> findAllByUser_Id(Long userId);

    @Transactional
    void deleteAllByUser_IdIn(Collection<Long> userIds);
}
