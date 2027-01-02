package com.digitalqueue.persistence.repo;

import com.digitalqueue.persistence.entity.QuestionEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionRepository extends JpaRepository<QuestionEntity, UUID> {

    List<QuestionEntity> findByBusinessIdAndArchivedFalseOrderByPositionAsc(UUID businessId);
}
