package com.vigilantstream.domain.ports.out;

import com.vigilantstream.domain.model.SecurityAlert;
import java.util.Optional;
import java.util.UUID;

public interface AlertRepositoryPort {
    SecurityAlert save(SecurityAlert alert);
    Optional<SecurityAlert> findById(UUID id);
}
