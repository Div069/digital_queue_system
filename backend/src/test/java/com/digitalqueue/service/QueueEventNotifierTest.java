package com.digitalqueue.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.digitalqueue.api.dto.PublicBoardResponse;
import com.digitalqueue.domain.QueueStatus;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class QueueEventNotifierTest {

    private final UUID queueId = UUID.randomUUID();
    private final PublicBoardResponse board =
            new PublicBoardResponse(queueId, QueueStatus.OPEN, 1, List.of(), List.of());
    private final QueueEventNotifier notifier = new QueueEventNotifier();

    @AfterEach
    void clearTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void closedClientDoesNotFailTheCallerOrBlockOtherClients() {
        var closed = new FakeEmitter(true);
        var open = new FakeEmitter(false);
        notifier.register(queueId, closed);
        notifier.register(queueId, open);

        assertThatCode(() -> notifier.publishBoard(queueId, board)).doesNotThrowAnyException();
        notifier.publishBoard(queueId, board);

        assertThat(open.attempts).isEqualTo(2);
        assertThat(closed.attempts).as("dropped after the first failure").isEqualTo(1);
    }

    @Test
    void waitsForCommitBeforeSending() {
        var client = new FakeEmitter(false);
        notifier.register(queueId, client);
        TransactionSynchronizationManager.initSynchronization();

        notifier.publishBoard(queueId, board);
        assertThat(client.attempts).isZero();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(client.attempts).isEqualTo(1);
    }

    private static class FakeEmitter extends SseEmitter {
        private final boolean closed;
        private int attempts;

        FakeEmitter(boolean closed) {
            this.closed = closed;
        }

        @Override
        public void send(SseEventBuilder event) throws IOException {
            attempts++;
            if (closed) {
                throw new IOException("Broken pipe");
            }
        }

        @Override
        public synchronized void completeWithError(Throwable ex) {
            throw new IllegalStateException("AsyncContext already failed");
        }
    }
}
