package io.github.kenkanike.meteor.api.runner;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunnerRepository extends JpaRepository<Runner, UUID> {

    Optional<Runner> findByTokenHash(String tokenHash);

    List<Runner> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Runner> findByIdAndUserId(UUID id, UUID userId);
}
