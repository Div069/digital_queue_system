package com.digitalqueue.domain;

import java.util.List;

/** Only decides what a new business starts with. Owners can change all of it. */
public enum BusinessType {
    CAFE(
            VisitTiming.PREPARE_FIRST,
            List.of("Counter 1"),
            new StarterQuestion("What would you like?", true, true, List.of(
                    new StarterChoice("Filter coffee", 4),
                    new StarterChoice("Masala chai", 4),
                    new StarterChoice("Veg sandwich", 8)))),
    SALON(
            VisitTiming.TIMED_SERVICE,
            List.of("Chair 1", "Chair 2"),
            new StarterQuestion("What are you here for?", true, false, List.of(
                    new StarterChoice("Haircut", 30),
                    new StarterChoice("Beard trim", 15),
                    new StarterChoice("Massage", 45)))),
    MART(
            VisitTiming.CALL_ONLY,
            List.of("Counter 1", "Counter 2"),
            new StarterQuestion("How are you paying?", false, false, List.of(
                    new StarterChoice("Cash", null),
                    new StarterChoice("Card", null),
                    new StarterChoice("UPI", null)))),
    OTHER(VisitTiming.CALL_ONLY, List.of("Counter 1"), null);

    private final VisitTiming timing;
    private final List<String> counters;
    private final StarterQuestion question;

    BusinessType(VisitTiming timing, List<String> counters, StarterQuestion question) {
        this.timing = timing;
        this.counters = counters;
        this.question = question;
    }

    public VisitTiming timing() {
        return timing;
    }

    public List<String> counters() {
        return counters;
    }

    /** Null when customers just describe what they need. */
    public StarterQuestion question() {
        return question;
    }

    public record StarterQuestion(
            String prompt, boolean multiple, boolean quantities, List<StarterChoice> choices) {}

    public record StarterChoice(String name, Integer minutes) {}
}
