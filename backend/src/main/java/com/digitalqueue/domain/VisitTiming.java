package com.digitalqueue.domain;

/** When the work for a customer happens, which decides how waits are worked out. */
public enum VisitTiming {
    /** The order is made while the customer waits, then they're called (café). */
    PREPARE_FIRST,
    /** The work starts once the customer is at the counter (hairdresser). */
    TIMED_SERVICE,
    /** No times; staff call the next person (shop checkout). */
    CALL_ONLY
}
