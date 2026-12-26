package com.digitalqueue.service;

import com.digitalqueue.api.dto.QueueBoardResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@org.springframework.context.annotation.Profile("local")
public class QueueEventNotifier {

    private final Map<UUID, Set<SseEmitter>> emittersByQueue = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID queueId) {
        SseEmitter emitter = new SseEmitter(0L);
        emittersByQueue.computeIfAbsent(queueId, k -> new CopyOnWriteArraySet<>()).add(emitter);
        emitter.onCompletion(() -> remove(queueId, emitter));
        emitter.onTimeout(() -> remove(queueId, emitter));
        return emitter;
    }

    public void publishBoard(UUID queueId, QueueBoardResponse board) {
        Set<SseEmitter> emitters = emittersByQueue.getOrDefault(queueId, Set.of());
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("board").data(board));
            } catch (IOException ex) {
                emitter.completeWithError(ex);
                remove(queueId, emitter);
            }
        }
    }

    private void remove(UUID queueId, SseEmitter emitter) {
        Set<SseEmitter> set = emittersByQueue.get(queueId);
        if (set != null) {
            set.remove(emitter);
        }
    }
}