package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.ClaimEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimRepository extends JpaRepository<ClaimEntity, UUID> {

    Optional<ClaimEntity> findByTokenIdAndActiveTrue(UUID tokenId);

    Optional<ClaimEntity> findByVerificationCodeHashAndActiveTrue(String verificationCodeHash);
}