package com.digitalqueue.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Profile("local")
@ConditionalOnProperty(prefix = "digital-queue.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QueueKafkaProjector {

    private final QueueProjectionService projectionService;
    private final ObjectMapper objectMapper;

    public QueueKafkaProjector(QueueProjectionService projectionService, ObjectMapper objectMapper) {
        this.projectionService = projectionService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${digital-queue.kafka.topic}", groupId = "queue-projector")
    public void onEvent(String payload) {
        try {
            JsonNode node = objectMapper.readTree(payload);
            if (node.has("queueId")) {
                projectionService.onQueueChanged(UUID.fromString(node.get("queueId").asText()));
            }
        } catch (Exception ignored) {
            // malformed payload — skip
        }
    }
}