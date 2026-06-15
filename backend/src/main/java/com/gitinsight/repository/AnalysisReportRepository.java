package com.gitinsight.repository;

import com.gitinsight.model.AnalysisReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface AnalysisReportRepository extends JpaRepository<AnalysisReport, Long> {
    List<AnalysisReport> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<AnalysisReport> findFirstByRepositoryIdAndUserIdOrderByCreatedAtDesc(Long repositoryId, Long userId);
}
