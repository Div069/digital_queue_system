package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.QueueEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QueueRepository extends JpaRepository<QueueEntity, UUID> {}