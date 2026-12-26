package com.digitalqueue.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@org.springframework.context.annotation.Profile("local")
public class CallNextJdbc {

    private final JdbcTemplate jdbc;

    public CallNextJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> callNext(UUID queueId, UUID counterId) {
        String sql = """
                WITH next AS (
                    SELECT id FROM token
                    WHERE queue_id = ? AND status = 'WAITING'
                      AND (assigned_counter_id = ? OR assigned_counter_id IS NULL)
                    ORDER BY
                      CASE WHEN assigned_counter_id = ? THEN 0 ELSE 1 END,
                      sort_score ASC
                    LIMIT 1
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE token t
                SET status = 'CALLED',
                    called_at = NOW(),
                    counter_id = ?
                FROM next
                WHERE t.id = next.id
                RETURNING t.id
                """;
        List<UUID> ids = jdbc.query(
                sql,
                (rs, rowNum) -> (UUID) rs.getObject("id"),
                queueId,
                counterId,
                counterId,
                counterId);
        return ids.stream().findFirst();
    }
}