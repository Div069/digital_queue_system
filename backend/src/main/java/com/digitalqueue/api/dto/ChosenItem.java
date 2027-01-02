package com.digitalqueue.api.dto;

/** One thing a customer picked, as it was named and priced when they joined. */
public record ChosenItem(String name, int quantity, Integer priceMinor) {}
