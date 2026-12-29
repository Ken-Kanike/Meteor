package io.github.kenkanike.meteor.api.settings;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAiKeyRepository extends JpaRepository<UserAiKey, UUID> {

    List<UserAiKey> findByUserId(UUID userId);

    Optional<UserAiKey> findByUserIdAndProvider(UUID userId, String provider);
}
