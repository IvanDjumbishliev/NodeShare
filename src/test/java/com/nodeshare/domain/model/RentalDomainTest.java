package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InvalidRentalStateException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RentalDomainTest {

    private static final Instant START_TIME = Instant.parse("2026-03-01T10:00:00Z");

    private static final Instant EXPIRY_TIME = Instant.parse("2026-03-01T14:00:00Z");

    private static final ResourceVector SAMPLE_RESOURCES = new ResourceVector(2, 4096, 40);

    private static Rental createActiveRental() {
        return Rental.activate(
                11L,
                22L,
                SAMPLE_RESOURCES,
                new BigDecimal("2.5"),
                new BigDecimal("10"),
                START_TIME,
                EXPIRY_TIME);
    }

    @Test
    void activateCreatesActiveRentalWithEmptyInstanceRefAndReleaseTime() {
        Rental rental = createActiveRental();

        assertNull(rental.id());
        assertEquals(11L, rental.customerId());
        assertEquals(22L, rental.offerId());
        assertEquals(SAMPLE_RESOURCES, rental.allocatedResources());
        assertEquals(RentalStatus.ACTIVE, rental.status());
        assertTrue(rental.isActive());
        assertEquals(new BigDecimal("2.5000"), rental.agreedRate());
        assertEquals(new BigDecimal("10.00"), rental.charge());
        assertEquals(START_TIME, rental.startsAt());
        assertEquals(EXPIRY_TIME, rental.expiresAt());
        assertEquals(Optional.empty(), rental.instanceRef());
        assertEquals(Optional.empty(), rental.releasedAt());
    }

    @Test
    void activateRejectsInvalidIdentifiersNullOrZeroResourcesAndInvalidMoney() {
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        null,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        0L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        -1L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        null,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        0L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        -1L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        null,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        ResourceVector.ZERO,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        new BigDecimal("-0.0001"),
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        new BigDecimal("1.12345"),
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        new BigDecimal("-0.01"),
                        START_TIME,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        new BigDecimal("10.125"),
                        START_TIME,
                        EXPIRY_TIME));
    }

    @Test
    void activateRejectsNullTimestampsAndExpiryNotStrictlyAfterStart() {
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        null,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        null));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        START_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.activate(
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        START_TIME.minusSeconds(1)));
    }

    @Test
    void reconstituteAcceptsConsistentActiveTerminatedAndExpiredStates() {
        InstanceRef instanceRef = new InstanceRef("vm-100");
        Instant releaseTime = START_TIME.plusSeconds(3600);

        Rental activeRental = Rental.reconstitute(
                100L,
                11L,
                22L,
                SAMPLE_RESOURCES,
                RentalStatus.ACTIVE,
                BigDecimal.ONE,
                BigDecimal.TEN,
                START_TIME,
                EXPIRY_TIME,
                instanceRef,
                null);
        Rental terminatedRental = Rental.reconstitute(
                101L,
                11L,
                22L,
                SAMPLE_RESOURCES,
                RentalStatus.TERMINATED,
                BigDecimal.ONE,
                BigDecimal.TEN,
                START_TIME,
                EXPIRY_TIME,
                instanceRef,
                releaseTime);
        Rental expiredRental = Rental.reconstitute(
                102L,
                11L,
                22L,
                SAMPLE_RESOURCES,
                RentalStatus.EXPIRED,
                BigDecimal.ONE,
                BigDecimal.TEN,
                START_TIME,
                EXPIRY_TIME,
                null,
                EXPIRY_TIME);

        assertEquals(100L, activeRental.id());
        assertTrue(activeRental.isActive());
        assertEquals(Optional.of(instanceRef), activeRental.instanceRef());
        assertEquals(Optional.empty(), activeRental.releasedAt());

        assertEquals(RentalStatus.TERMINATED, terminatedRental.status());
        assertFalse(terminatedRental.isActive());
        assertEquals(Optional.of(releaseTime), terminatedRental.releasedAt());

        assertEquals(RentalStatus.EXPIRED, expiredRental.status());
        assertFalse(expiredRental.isActive());
        assertEquals(Optional.of(EXPIRY_TIME), expiredRental.releasedAt());
    }

    @Test
    void reconstituteRejectsInvalidIdNullStatusOrInconsistentReleasedAt() {
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        null,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        RentalStatus.ACTIVE,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        null));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        0L,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        RentalStatus.ACTIVE,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        null));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        -1L,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        RentalStatus.ACTIVE,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        null));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        100L,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        null,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        null));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        100L,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        RentalStatus.ACTIVE,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        EXPIRY_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        100L,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        RentalStatus.TERMINATED,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        null));
        assertThrows(
                DomainValidationException.class,
                () -> Rental.reconstitute(
                        100L,
                        11L,
                        22L,
                        SAMPLE_RESOURCES,
                        RentalStatus.EXPIRED,
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        START_TIME,
                        EXPIRY_TIME,
                        null,
                        null));
    }

    @Test
    void ownershipChecksAcceptCustomerAndRejectNullOrDifferentUser() {
        Rental rental = createActiveRental();

        assertTrue(rental.isOwnedBy(11L));
        assertFalse(rental.isOwnedBy(99L));
        assertFalse(rental.isOwnedBy(null));

        assertDoesNotThrow(() -> rental.requireOwnedBy(11L));
        assertThrows(DomainValidationException.class, () -> rental.requireOwnedBy(null));
        assertThrows(UnauthorizedOperationException.class, () -> rental.requireOwnedBy(99L));
    }

    @Test
    void assignInstanceRefSucceedsOnceWhileActiveAndRejectsNullOrSecondAssignment() {
        Rental rental = createActiveRental();
        InstanceRef firstRef = new InstanceRef("container-01");
        InstanceRef secondRef = new InstanceRef("container-02");

        assertThrows(DomainValidationException.class, () -> rental.assignInstanceRef(null));

        rental.assignInstanceRef(firstRef);
        assertEquals(Optional.of(firstRef), rental.instanceRef());

        assertThrows(InvalidRentalStateException.class, () -> rental.assignInstanceRef(secondRef));
        assertEquals(Optional.of(firstRef), rental.instanceRef());
    }

    @Test
    void assignInstanceRefRejectsTerminatedAndExpiredRentals() {
        InstanceRef instanceRef = new InstanceRef("container-99");
        Rental terminatedRental = createActiveRental();
        terminatedRental.terminate(START_TIME.plusSeconds(60));

        Rental expiredRental = createActiveRental();
        expiredRental.expire(EXPIRY_TIME);

        assertThrows(
                InvalidRentalStateException.class,
                () -> terminatedRental.assignInstanceRef(instanceRef));
        assertThrows(
                InvalidRentalStateException.class,
                () -> expiredRental.assignInstanceRef(instanceRef));
    }

    @Test
    void terminateRejectsNullAndTimestampBeforeStartOnActiveRental() {
        Rental rental = createActiveRental();

        assertThrows(DomainValidationException.class, () -> rental.terminate(null));
        assertThrows(
                DomainValidationException.class,
                () -> rental.terminate(START_TIME.minusSeconds(1)));
        assertEquals(RentalStatus.ACTIVE, rental.status());
        assertEquals(Optional.empty(), rental.releasedAt());
    }

    @Test
    void terminateSucceedsAtStartBetweenStartAndExpiryAtExpiryAndAfterExpiry() {
        Rental terminatedAtStart = createActiveRental();
        assertTrue(terminatedAtStart.terminate(START_TIME));
        assertEquals(RentalStatus.TERMINATED, terminatedAtStart.status());
        assertEquals(Optional.of(START_TIME), terminatedAtStart.releasedAt());

        Instant midRentalTime = START_TIME.plusSeconds(1800);
        Rental terminatedMidway = createActiveRental();
        assertTrue(terminatedMidway.terminate(midRentalTime));
        assertEquals(RentalStatus.TERMINATED, terminatedMidway.status());
        assertEquals(Optional.of(midRentalTime), terminatedMidway.releasedAt());

        Rental terminatedAtExpiry = createActiveRental();
        assertTrue(terminatedAtExpiry.terminate(EXPIRY_TIME));
        assertEquals(RentalStatus.TERMINATED, terminatedAtExpiry.status());
        assertEquals(Optional.of(EXPIRY_TIME), terminatedAtExpiry.releasedAt());

        Instant afterExpiryTime = EXPIRY_TIME.plusSeconds(300);
        Rental terminatedAfterExpiry = createActiveRental();
        assertTrue(terminatedAfterExpiry.terminate(afterExpiryTime));
        assertEquals(RentalStatus.TERMINATED, terminatedAfterExpiry.status());
        assertEquals(Optional.of(afterExpiryTime), terminatedAfterExpiry.releasedAt());
    }

    @Test
    void terminateOnTerminatedRentalReturnsFalseAndShortCircuitsBeforeStartTimestampCheck() {
        Instant originalTerminationTime = START_TIME.plusSeconds(600);
        Rental rental = createActiveRental();
        assertTrue(rental.terminate(originalTerminationTime));

        Instant timestampBeforeStart = START_TIME.minusSeconds(3600);
        assertFalse(rental.terminate(timestampBeforeStart));
        assertEquals(RentalStatus.TERMINATED, rental.status());
        assertEquals(Optional.of(originalTerminationTime), rental.releasedAt());
    }

    @Test
    void terminateOnExpiredRentalReturnsFalseAndPreservesExpiredStatusAndReleaseTime() {
        Rental rental = createActiveRental();
        assertTrue(rental.expire(EXPIRY_TIME));

        assertFalse(rental.terminate(EXPIRY_TIME.plusSeconds(120)));
        assertFalse(rental.terminate(START_TIME.minusSeconds(120)));
        assertEquals(RentalStatus.EXPIRED, rental.status());
        assertEquals(Optional.of(EXPIRY_TIME), rental.releasedAt());
    }

    @Test
    void expireRejectsNullAndTimestampBeforeExpiryOnActiveRental() {
        Rental rental = createActiveRental();

        assertThrows(DomainValidationException.class, () -> rental.expire(null));
        assertThrows(
                InvalidRentalStateException.class,
                () -> rental.expire(EXPIRY_TIME.minusSeconds(1)));
        assertEquals(RentalStatus.ACTIVE, rental.status());
        assertEquals(Optional.empty(), rental.releasedAt());
    }

    @Test
    void expireSucceedsAtExactExpiryAndAfterExpiry() {
        Rental expiredAtExactBoundary = createActiveRental();
        assertTrue(expiredAtExactBoundary.expire(EXPIRY_TIME));
        assertEquals(RentalStatus.EXPIRED, expiredAtExactBoundary.status());
        assertEquals(Optional.of(EXPIRY_TIME), expiredAtExactBoundary.releasedAt());

        Instant lateSweepTime = EXPIRY_TIME.plusSeconds(900);
        Rental expiredAfterBoundary = createActiveRental();
        assertTrue(expiredAfterBoundary.expire(lateSweepTime));
        assertEquals(RentalStatus.EXPIRED, expiredAfterBoundary.status());
        assertEquals(Optional.of(lateSweepTime), expiredAfterBoundary.releasedAt());
    }

    @Test
    void expireOnExpiredOrTerminatedRentalReturnsFalseAndPreservesOriginalState() {
        Rental expiredRental = createActiveRental();
        assertTrue(expiredRental.expire(EXPIRY_TIME));

        assertFalse(expiredRental.expire(EXPIRY_TIME.plusSeconds(300)));
        assertFalse(expiredRental.expire(START_TIME));
        assertEquals(RentalStatus.EXPIRED, expiredRental.status());
        assertEquals(Optional.of(EXPIRY_TIME), expiredRental.releasedAt());

        Instant terminationTime = START_TIME.plusSeconds(1200);
        Rental terminatedRental = createActiveRental();
        assertTrue(terminatedRental.terminate(terminationTime));

        assertFalse(terminatedRental.expire(EXPIRY_TIME.plusSeconds(60)));
        assertEquals(RentalStatus.TERMINATED, terminatedRental.status());
        assertEquals(Optional.of(terminationTime), terminatedRental.releasedAt());
    }
}
