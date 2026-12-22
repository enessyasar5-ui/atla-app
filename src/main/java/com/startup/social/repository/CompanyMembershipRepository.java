package com.startup.social.repository;

import java.util.List;

import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.Query;

import com.startup.social.entity.CompanyMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Optional;

public interface CompanyMembershipRepository extends JpaRepository<CompanyMembership, Long> {
    @EntityGraph(attributePaths = "company")
    Optional<CompanyMembership> findFirstByUserIdAndActiveTrue(Long userId);
    boolean existsByUserIdAndActiveTrue(Long userId);

    @EntityGraph(attributePaths = "company")
    List<CompanyMembership> findAllByUser_Id(Long userId);

    @EntityGraph(attributePaths = "user")
    List<CompanyMembership> findAllByCompanyIdAndActiveTrue(Long companyId);

    @Transactional
    void deleteAllByUser_IdIn(Collection<Long> userIds);
}
