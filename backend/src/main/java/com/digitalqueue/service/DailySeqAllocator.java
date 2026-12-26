package com.digitalqueue.service;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class DailySeqAllocator {

    private final JdbcTemplate jdbc;

    public DailySeqAllocator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Serializes enroll for a queue on a service day (lock queue row, then next seq).
     */
    public int nextDailySeq(UUID queueId, LocalDate serviceDate) {
        jdbc.queryForObject("SELECT id FROM queue WHERE id = ? FOR UPDATE", UUID.class, queueId);
        Integer seq = jdbc.queryForObject(
                """
                        SELECT COALESCE(MAX(daily_seq), 0) + 1
                        FROM token
                        WHERE queue_id = ? AND service_date = ?
                        """,
                Integer.class,
                queueId,
                serviceDate);
        return seq == null ? 1 : seq;
    }
}