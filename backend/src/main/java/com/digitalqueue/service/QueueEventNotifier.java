package com.digitalqueue.service;

import com.digitalqueue.api.dto.PublicBoardResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@org.springframework.context.annotation.Profile("local")
public class QueueEventNotifier {

    private final Map<UUID, Set<SseEmitter>> emittersByQueue = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID queueId) {
        return register(queueId, new SseEmitter(0L));
    }

    SseEmitter register(UUID queueId, SseEmitter emitter) {
        emittersByQueue.computeIfAbsent(queueId, k -> new CopyOnWriteArraySet<>()).add(emitter);
        emitter.onCompletion(() -> remove(queueId, emitter));
        emitter.onTimeout(() -> remove(queueId, emitter));
        emitter.onError(ex -> remove(queueId, emitter));
        return emitter;
    }

    /** Sends after commit, so a client that refetches on this event reads the new state. */
    public void publishBoard(UUID queueId, PublicBoardResponse board) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            send(queueId, board);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                send(queueId, board);
            }
        });
    }

    private void send(UUID queueId, PublicBoardResponse board) {
        Set<SseEmitter> emitters = emittersByQueue.getOrDefault(queueId, Set.of());
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("board").data(board));
            } catch (IOException | IllegalStateException ex) {
                // The client has gone and the container closes the connection. Calling completeWithError
                // here can throw, which would skip the remaining clients and fail the caller's request.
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