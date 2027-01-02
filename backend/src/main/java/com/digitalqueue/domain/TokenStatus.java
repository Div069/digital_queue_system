package com.digitalqueue.domain;

import java.util.List;

public enum TokenStatus {
    WAITING,
    CALLED,
    /** At the counter with the code checked; only used when the service starts after the call. */
    IN_SERVICE,
    SERVED,
    CANCELLED,
    NO_SHOW;

    /** Still waiting or being dealt with. */
    public static final List<TokenStatus> ACTIVE = List.of(WAITING, CALLED, IN_SERVICE);
}