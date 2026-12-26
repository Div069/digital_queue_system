package com.digitalqueue.service;

import com.digitalqueue.config.DigitalQueueProperties;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("local")
@ConditionalOnProperty(prefix = "digital-queue.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayService {

    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final DigitalQueueProperties properties;

    public OutboxRelayService(
            JdbcTemplate jdbc,
            KafkaTemplate<String, String> kafkaTemplate,
            DigitalQueueProperties properties) {
        this.jdbc = jdbc;
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
    }

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void relay() {
        List<Long> ids = jdbc.query(
                """
                        SELECT id FROM outbox
                        WHERE published_at IS NULL
                        ORDER BY id
                        LIMIT 25
                        FOR UPDATE SKIP LOCKED
                        """,
                (rs, rowNum) -> rs.getLong("id"));

        for (Long id : ids) {
            String payload = jdbc.queryForObject(
                    "SELECT payload::text FROM outbox WHERE id = ?", String.class, id);
            String queueKey = jdbc.queryForObject(
                    "SELECT aggregate_id::text FROM outbox WHERE id = ?", String.class, id);
            kafkaTemplate.send(properties.kafka().topic(), queueKey, payload);
            jdbc.update(
                    "UPDATE outbox SET published_at = ? WHERE id = ?",
                    Timestamp.from(Instant.now()),
                    id);
        }
    }
}