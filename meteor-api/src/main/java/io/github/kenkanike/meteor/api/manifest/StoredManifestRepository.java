package io.github.kenkanike.meteor.api.manifest;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredManifestRepository extends JpaRepository<StoredManifest, UUID> {
}
