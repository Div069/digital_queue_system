package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.PushSubscriptionEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscriptionEntity, UUID> {

    List<PushSubscriptionEntity> findByTokenId(UUID tokenId);
}