package com.digitalqueue.persistence.repo;

import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.persistence.entity.TokenEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TokenRepository extends JpaRepository<TokenEntity, UUID> {

    @Query("""
            select count(t) from TokenEntity t
            where t.queueId = :queueId and t.status = com.digitalqueue.domain.TokenStatus.WAITING
              and t.sortScore < :sortScore
            """)
    long countAhead(@Param("queueId") UUID queueId, @Param("sortScore") long sortScore);

    @Query(value = """
            select coalesce(max(daily_seq), 0) from token
            where queue_id = :queueId and service_date = current_date
            """, nativeQuery = true)
    int maxDailySeqToday(@Param("queueId") UUID queueId);

    List<TokenEntity> findByQueueIdAndStatusOrderBySortScoreAsc(UUID queueId, TokenStatus status);

    List<TokenEntity> findByQueueIdAndStatusInOrderBySortScoreAsc(UUID queueId, List<TokenStatus> statuses);

    List<TokenEntity> findByQueueIdAndStatusAndAssignedCounterIdOrderBySortScoreAsc(
            UUID queueId, TokenStatus status, UUID assignedCounterId);

    long countByQueueIdAndStatus(UUID queueId, TokenStatus status);

    long countByQueueIdAndStatusIn(UUID queueId, List<TokenStatus> statuses);

    long countByQueueIdAndStatusAndCounterId(UUID queueId, TokenStatus status, UUID counterId);

    long countByQueueIdAndStatusAndAssignedCounterId(UUID queueId, TokenStatus status, UUID assignedCounterId);

    long countByQueueIdAndStatusInAndAssignedCounterId(
            UUID queueId, List<TokenStatus> statuses, UUID assignedCounterId);

    @Query("""
            select count(t) from TokenEntity t
            where t.queueId = :queueId and t.status = :status and t.assignedCounterId is not null
            """)
    long countByQueueIdAndStatusAndAssignedCounterIdNotNull(
            @Param("queueId") UUID queueId, @Param("status") TokenStatus status);

    @Query("""
            select count(t) from TokenEntity t
            where t.queueId = :queueId and t.status = com.digitalqueue.domain.TokenStatus.WAITING
              and t.assignedCounterId = :counterId and t.sortScore < :sortScore
            """)
    long countAheadOnAssignedCounter(
            @Param("queueId") UUID queueId, @Param("counterId") UUID counterId, @Param("sortScore") long sortScore);

    List<TokenEntity> findByQueueIdAndStatusInAndCounterIdOrderBySortScoreAsc(
            UUID queueId, List<TokenStatus> statuses, UUID counterId);

    /** Queues where someone at the front may be due a call. */
    @Query("""
            select distinct t.queueId from TokenEntity t
            where t.status = com.digitalqueue.domain.TokenStatus.WAITING and t.waitFinalizedAt is not null
            """)
    List<UUID> findQueueIdsWithRunningTimers();

    Optional<TokenEntity> findByQueueIdAndPhoneHashAndStatusIn(
            UUID queueId, String phoneHash, List<TokenStatus> statuses);
}