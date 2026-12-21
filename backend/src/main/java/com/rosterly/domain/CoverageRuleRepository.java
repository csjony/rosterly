package com.rosterly.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoverageRuleRepository extends JpaRepository<CoverageRule, Long> {
    List<CoverageRule> findByTeamId(Long teamId);
}
