package com.startup.social.audit;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

import java.util.List;

/** Bilerek JpaRepository değil: silme ve güncelleme metodu hiç yok. */
interface DecisionRepository extends Repository<Decision, Long> {

    Decision save(Decision decision);

    @EntityGraph(attributePaths = "admin")
    List<Decision> findTop100ByOrderByCreatedAtDescIdDesc();
}
