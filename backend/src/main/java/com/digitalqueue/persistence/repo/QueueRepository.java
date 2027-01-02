package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.QueueEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QueueRepository extends JpaRepository<QueueEntity, UUID> {

    /** Each business has one queue. */
    Optional<QueueEntity> findFirstByBusinessIdOrderByCreatedAtAsc(UUID businessId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from QueueEntity q where q.id = :id")
    Optional<QueueEntity> findByIdForUpdate(@Param("id") UUID id);
}