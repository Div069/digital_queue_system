package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.ChoiceEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChoiceRepository extends JpaRepository<ChoiceEntity, UUID> {

    List<ChoiceEntity> findByQuestionIdInAndArchivedFalseOrderByPositionAsc(Collection<UUID> questionIds);
}
