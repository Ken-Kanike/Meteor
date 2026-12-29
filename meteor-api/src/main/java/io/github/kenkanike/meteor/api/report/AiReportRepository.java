package io.github.kenkanike.meteor.api.report;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiReportRepository extends JpaRepository<AiReport, UUID> {

    Optional<AiReport> findFirstByKindAndInputHashOrderByCreatedAtDesc(AiReport.Kind kind, String inputHash);

    Optional<AiReport> findFirstByRunIdAndKindOrderByCreatedAtDesc(UUID runId, AiReport.Kind kind);

    Optional<AiReport> findFirstByPlanIdAndKindOrderByCreatedAtDesc(UUID planId, AiReport.Kind kind);
}
