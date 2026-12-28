package io.github.kenkanike.meteor.api.run;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunRepository extends JpaRepository<Run, UUID> {

    Optional<Run> findByIdAndUserId(UUID id, UUID userId);

    List<Run> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);

    boolean existsByUserIdAndStatusIn(UUID userId, Collection<RunStatus> statuses);

    Optional<Run> findByIdAndRunnerId(UUID id, UUID runnerId);

    List<Run> findTop200ByStatusInAndCreatedAtBefore(Collection<RunStatus> statuses, Instant before);
}
