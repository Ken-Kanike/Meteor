package io.github.kenkanike.meteor.api.target;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TargetRepository extends JpaRepository<Target, UUID> {

    List<Target> findByUserIdOrderByHost(UUID userId);

    Optional<Target> findByIdAndUserId(UUID id, UUID userId);

    Optional<Target> findByUserIdAndHost(UUID userId, String host);
}
