package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.StaffUserEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffUserRepository extends JpaRepository<StaffUserEntity, UUID> {

    Optional<StaffUserEntity> findByUsername(String username);

    boolean existsByUsername(String username);

    List<StaffUserEntity> findByBusinessIdOrderByUsernameAsc(UUID businessId);
}
