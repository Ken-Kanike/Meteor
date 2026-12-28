package io.github.kenkanike.meteor.api.plan;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredPlanRepository extends JpaRepository<StoredPlan, UUID> {

    List<StoredPlan> findByUserIdOrderByUpdatedAtDesc(UUID userId);

    Optional<StoredPlan> findByIdAndUserId(UUID id, UUID userId);

    long countByUserId(UUID userId);
}
