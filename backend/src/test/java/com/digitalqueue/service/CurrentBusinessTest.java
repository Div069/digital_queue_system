package com.digitalqueue.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.digitalqueue.config.AccountPrincipal;
import com.digitalqueue.domain.StaffRole;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.QueueEntity;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.QueueRepository;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class CurrentBusinessTest {

    private final QueueRepository queues = mock(QueueRepository.class);
    private final TokenRepository tokens = mock(TokenRepository.class);
    private final CurrentBusiness current = new CurrentBusiness(queues, tokens);

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyReachesItsOwnQueuesAndTickets() {
        UUID mine = UUID.randomUUID();
        UUID theirs = UUID.randomUUID();
        signIn(mine);
        UUID myQueue = queueOf(mine);
        UUID theirQueue = queueOf(theirs);

        assertThatCode(() -> current.requireQueue(myQueue)).doesNotThrowAnyException();
        assertThatCode(() -> current.requireToken(tokenIn(myQueue))).doesNotThrowAnyException();
        assertThatThrownBy(() -> current.requireQueue(theirQueue)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> current.requireToken(tokenIn(theirQueue))).isInstanceOf(ApiException.class);
        assertThat(current.is(mine)).isTrue();
        assertThat(current.is(theirs)).isFalse();
    }

    @Test
    void nobodySignedInBelongsToNoBusiness() {
        assertThat(current.is(UUID.randomUUID())).isFalse();
    }

    private static void signIn(UUID businessId) {
        var account = new AccountPrincipal("asha", "hash", StaffRole.OWNER, businessId);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        account, null, account.getAuthorities()));
    }

    private UUID queueOf(UUID businessId) {
        QueueEntity queue = new QueueEntity();
        queue.setId(UUID.randomUUID());
        queue.setBusinessId(businessId);
        when(queues.findById(queue.getId())).thenReturn(Optional.of(queue));
        return queue.getId();
    }

    private UUID tokenIn(UUID queueId) {
        TokenEntity token = new TokenEntity();
        token.setId(UUID.randomUUID());
        token.setQueueId(queueId);
        when(tokens.findById(token.getId())).thenReturn(Optional.of(token));
        return token.getId();
    }
}
