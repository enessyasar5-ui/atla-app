package com.startup.social.company;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface CompanyInviteRepository extends JpaRepository<CompanyInvite, Long> {

    /** Satır kilidi: kodun son hakkını aynı anda iki kişi kullanamaz. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from CompanyInvite i where i.code = :code")
    Optional<CompanyInvite> findByCodeForUpdate(@Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from CompanyInvite i where i.id = :id")
    Optional<CompanyInvite> findByIdForUpdate(@Param("id") Long id);

    List<CompanyInvite> findAllByCompanyIdOrderByCreatedAtDesc(Long companyId);
}
