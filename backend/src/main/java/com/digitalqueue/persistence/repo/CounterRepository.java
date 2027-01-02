package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.CounterEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CounterRepository extends JpaRepository<CounterEntity, UUID> {

    Optional<CounterEntity> findByIdAndQueueIdAndActiveTrue(UUID id, UUID queueId);

    List<CounterEntity> findByQueueIdAndActiveTrueOrderByPositionAscIdAsc(UUID queueId);

    long countByQueueIdAndActiveTrue(UUID queueId);
}