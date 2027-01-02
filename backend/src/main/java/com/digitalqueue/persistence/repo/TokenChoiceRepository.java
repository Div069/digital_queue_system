package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.TokenChoiceEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenChoiceRepository extends JpaRepository<TokenChoiceEntity, UUID> {

    List<TokenChoiceEntity> findByTokenIdInOrderByPositionAsc(Collection<UUID> tokenIds);
}
