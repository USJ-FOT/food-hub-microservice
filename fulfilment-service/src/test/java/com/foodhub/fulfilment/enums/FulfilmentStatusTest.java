package com.foodhub.fulfilment.enums;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.foodhub.fulfilment.enums.FulfilmentStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class FulfilmentStatusTest {

    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @CsvSource({
            "AWAITING_COLLECTION, COLLECTED",
            "UNASSIGNED, ASSIGNED",
            "ASSIGNED, OUT_FOR_DELIVERY",
            "OUT_FOR_DELIVERY, DELIVERED"
    })
    void allowedTransitions(FulfilmentStatus from, FulfilmentStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @CsvSource({
            // skipping steps
            "UNASSIGNED, OUT_FOR_DELIVERY",
            "UNASSIGNED, DELIVERED",
            "ASSIGNED, DELIVERED",
            // going backwards
            "ASSIGNED, UNASSIGNED",
            "OUT_FOR_DELIVERY, ASSIGNED",
            "COLLECTED, AWAITING_COLLECTION",
            // crossing between collection and delivery flows
            "AWAITING_COLLECTION, OUT_FOR_DELIVERY",
            "AWAITING_COLLECTION, DELIVERED",
            "UNASSIGNED, COLLECTED",
            "OUT_FOR_DELIVERY, COLLECTED",
            // same status
            "ASSIGNED, ASSIGNED",
            "AWAITING_COLLECTION, AWAITING_COLLECTION"
    })
    void rejectedTransitions(FulfilmentStatus from, FulfilmentStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @Test
    void finalStatusesCannotChange() {
        for (FulfilmentStatus target : FulfilmentStatus.values()) {
            assertThat(COLLECTED.canTransitionTo(target)).isFalse();
            assertThat(DELIVERED.canTransitionTo(target)).isFalse();
        }
        assertThat(COLLECTED.isFinal()).isTrue();
        assertThat(DELIVERED.isFinal()).isTrue();
        assertThat(OUT_FOR_DELIVERY.isFinal()).isFalse();
    }

    @Test
    void nullTargetIsRejected() {
        assertThat(UNASSIGNED.canTransitionTo(null)).isFalse();
    }

    @Test
    void initialStatusDependsOnType() {
        assertThat(FulfilmentStatus.initialFor(FulfilmentType.COLLECTION)).isEqualTo(AWAITING_COLLECTION);
        assertThat(FulfilmentStatus.initialFor(FulfilmentType.DELIVERY)).isEqualTo(UNASSIGNED);
    }
}
