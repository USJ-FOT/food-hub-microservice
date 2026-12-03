package com.foodhub.kitchen.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class TicketStatusTest {

    @ParameterizedTest(name = "{0} -> {1} allowed = {2}")
    @CsvSource({
            "RECEIVED,  RECEIVED,  false",
            "RECEIVED,  PREPARING, true",
            "RECEIVED,  READY,     false",
            "PREPARING, RECEIVED,  false",
            "PREPARING, PREPARING, false",
            "PREPARING, READY,     true",
            "READY,     RECEIVED,  false",
            "READY,     PREPARING, false",
            "READY,     READY,     false"
    })
    @DisplayName("Only RECEIVED -> PREPARING -> READY is allowed")
    void transitionMatrix(TicketStatus from, TicketStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    @DisplayName("Transition to null is never allowed")
    void nullTargetRejected() {
        for (TicketStatus status : TicketStatus.values()) {
            assertThat(status.canTransitionTo(null)).isFalse();
        }
    }
}
