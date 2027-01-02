package com.digitalqueue.persistence.repo;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Which choices each counter is limited to. */
@Component
@Profile("local")
public class CounterChoiceJdbc {

    private final JdbcTemplate jdbc;

    public CounterChoiceJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Counters that handle everything are absent from the map. */
    public Map<UUID, Set<UUID>> findByQueueId(UUID queueId) {
        Map<UUID, Set<UUID>> byCounter = new HashMap<>();
        jdbc.query(
                """
                        SELECT cc.counter_id, cc.choice_id FROM counter_choice cc
                        JOIN counter c ON c.id = cc.counter_id
                        WHERE c.queue_id = ?
                        """,
                rs -> {
                    byCounter
                            .computeIfAbsent(rs.getObject("counter_id", UUID.class), k -> new HashSet<>())
                            .add(rs.getObject("choice_id", UUID.class));
                },
                queueId);
        return byCounter;
    }

    public void replace(UUID counterId, Collection<UUID> choiceIds) {
        jdbc.update("DELETE FROM counter_choice WHERE counter_id = ?", counterId);
        jdbc.batchUpdate(
                "INSERT INTO counter_choice (counter_id, choice_id) VALUES (?, ?)",
                List.copyOf(choiceIds).stream().map(id -> new Object[] {counterId, id}).toList());
    }
}
