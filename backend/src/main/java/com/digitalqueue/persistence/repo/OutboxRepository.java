package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.OutboxEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxRepository extends JpaRepository<OutboxEntity, Long> {}