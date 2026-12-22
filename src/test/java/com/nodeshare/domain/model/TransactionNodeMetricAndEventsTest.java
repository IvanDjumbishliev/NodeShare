package com.nodeshare.domain.model;

import com.nodeshare.domain.event.DomainEvent;
import com.nodeshare.domain.event.RentalActivatedEvent;
import com.nodeshare.domain.event.RentalReleasedEvent;
import com.nodeshare.domain.exception.DomainValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionNodeMetricAndEventsTest {

    private static final Instant SAMPLE_TIME = Instant.parse("2026-03-01T12:00:00Z");

    private static final ResourceVector SAMPLE_RESOURCES = new ResourceVector(2, 2048, 30);

    @Test
    void transactionChargeCreatesChargeRecordWithNormalizedAmount() {
        Transaction transaction = Transaction.charge(15L, new BigDecimal("19.5"), SAMPLE_TIME);

        assertNull(transaction.id());
        assertEquals(15L, transaction.rentalId());
        assertEquals(new BigDecimal("19.50"), transaction.amount());
        assertEquals(TransactionType.CHARGE, transaction.type());
        assertEquals(SAMPLE_TIME, transaction.createdAt());
    }

    @Test
    void transactionReconstituteAcceptsPositiveIdAndRejectsInvalidId() {
        Transaction reconstituted = Transaction.reconstitute(
                99L,
                15L,
                User.MAX_BALANCE,
                TransactionType.CHARGE,
                SAMPLE_TIME);

        assertEquals(99L, reconstituted.id());
        assertEquals(User.MAX_BALANCE, reconstituted.amount());

        assertThrows(
                DomainValidationException.class,
                () -> Transaction.reconstitute(
                        null,
                        15L,
                        BigDecimal.ONE,
                        TransactionType.CHARGE,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.reconstitute(
                        0L,
                        15L,
                        BigDecimal.ONE,
                        TransactionType.CHARGE,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.reconstitute(
                        -1L,
                        15L,
                        BigDecimal.ONE,
                        TransactionType.CHARGE,
                        SAMPLE_TIME));
    }

    @Test
    void transactionRejectsInvalidRentalIdNullFieldsAndInvalidAmounts() {
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(null, BigDecimal.ONE, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(0L, BigDecimal.ONE, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(-1L, BigDecimal.ONE, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(15L, BigDecimal.ONE, null));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.reconstitute(99L, 15L, BigDecimal.ONE, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(15L, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(15L, new BigDecimal("-0.01"), SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(15L, new BigDecimal("1.125"), SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> Transaction.charge(
                        15L,
                        new BigDecimal("1000000000000.00"),
                        SAMPLE_TIME));
    }

    @Test
    void nodeMetricRecordAndReconstituteAcceptZeroAndHundredCpuLoadBoundaries() {
        NodeMetric minimumLoadMetric = NodeMetric.record(
                4L,
                SAMPLE_TIME,
                NodeStatus.ONLINE,
                new BigDecimal("0.00"),
                0);
        NodeMetric maximumLoadMetric = NodeMetric.reconstitute(
                88L,
                4L,
                SAMPLE_TIME,
                NodeStatus.OFFLINE,
                new BigDecimal("100.00"),
                4096);

        assertNull(minimumLoadMetric.id());
        assertEquals(4L, minimumLoadMetric.nodeId());
        assertEquals(SAMPLE_TIME, minimumLoadMetric.recordedAt());
        assertEquals(NodeStatus.ONLINE, minimumLoadMetric.status());
        assertEquals(new BigDecimal("0.00"), minimumLoadMetric.cpuLoad());
        assertEquals(0, minimumLoadMetric.ramUsedMb());

        assertEquals(88L, maximumLoadMetric.id());
        assertEquals(NodeStatus.OFFLINE, maximumLoadMetric.status());
        assertEquals(new BigDecimal("100.00"), maximumLoadMetric.cpuLoad());
        assertEquals(4096, maximumLoadMetric.ramUsedMb());
    }

    @Test
    void nodeMetricRejectsNegativeAboveHundredExcessiveScaleOrNullCpuLoad() {
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(4L, SAMPLE_TIME, NodeStatus.ONLINE, null, 512));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(
                        4L,
                        SAMPLE_TIME,
                        NodeStatus.ONLINE,
                        new BigDecimal("-0.01"),
                        512));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(
                        4L,
                        SAMPLE_TIME,
                        NodeStatus.ONLINE,
                        new BigDecimal("100.01"),
                        512));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(
                        4L,
                        SAMPLE_TIME,
                        NodeStatus.ONLINE,
                        new BigDecimal("50.123"),
                        512));
    }

    @Test
    void nodeMetricRejectsInvalidIdsNegativeRamAndNullFields() {
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(null, SAMPLE_TIME, NodeStatus.ONLINE, BigDecimal.ZERO, 0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(0L, SAMPLE_TIME, NodeStatus.ONLINE, BigDecimal.ZERO, 0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(-1L, SAMPLE_TIME, NodeStatus.ONLINE, BigDecimal.ZERO, 0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(4L, null, NodeStatus.ONLINE, BigDecimal.ZERO, 0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(4L, SAMPLE_TIME, null, BigDecimal.ZERO, 0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.record(4L, SAMPLE_TIME, NodeStatus.ONLINE, BigDecimal.ZERO, -1));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.reconstitute(
                        null,
                        4L,
                        SAMPLE_TIME,
                        NodeStatus.ONLINE,
                        BigDecimal.ZERO,
                        0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.reconstitute(
                        0L,
                        4L,
                        SAMPLE_TIME,
                        NodeStatus.ONLINE,
                        BigDecimal.ZERO,
                        0));
        assertThrows(
                DomainValidationException.class,
                () -> NodeMetric.reconstitute(
                        -1L,
                        4L,
                        SAMPLE_TIME,
                        NodeStatus.ONLINE,
                        BigDecimal.ZERO,
                        0));
    }

    @Test
    void rentalActivatedEventAcceptsNonNullAndNullInstanceRefAndNormalizesCharge() {
        InstanceRef instanceRef = new InstanceRef("instance-abc");
        RentalActivatedEvent withInstance = new RentalActivatedEvent(
                1L,
                2L,
                3L,
                4L,
                SAMPLE_RESOURCES,
                new BigDecimal("12.5"),
                instanceRef,
                SAMPLE_TIME);
        DomainEvent withoutInstance = new RentalActivatedEvent(
                1L,
                2L,
                3L,
                4L,
                SAMPLE_RESOURCES,
                BigDecimal.ZERO,
                null,
                SAMPLE_TIME);

        assertEquals(1L, withInstance.rentalId());
        assertEquals(2L, withInstance.nodeId());
        assertEquals(3L, withInstance.offerId());
        assertEquals(4L, withInstance.customerId());
        assertEquals(SAMPLE_RESOURCES, withInstance.allocatedResources());
        assertEquals(new BigDecimal("12.50"), withInstance.charge());
        assertEquals(instanceRef, withInstance.instanceRef());
        assertEquals(SAMPLE_TIME, withInstance.occurredAt());
        assertEquals(SAMPLE_TIME, withoutInstance.occurredAt());
        assertNull(((RentalActivatedEvent) withoutInstance).instanceRef());
    }

    @Test
    void rentalActivatedEventRejectsInvalidIdsNullFieldsAndInvalidCharge() {
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        0L, 2L, 3L, 4L, SAMPLE_RESOURCES, BigDecimal.ONE, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L, -1L, 3L, 4L, SAMPLE_RESOURCES, BigDecimal.ONE, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L, 2L, null, 4L, SAMPLE_RESOURCES, BigDecimal.ONE, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L, 2L, 3L, 0L, SAMPLE_RESOURCES, BigDecimal.ONE, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L, 2L, 3L, 4L, null, BigDecimal.ONE, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L, 2L, 3L, 4L, SAMPLE_RESOURCES, BigDecimal.ONE, null, null));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L, 2L, 3L, 4L, SAMPLE_RESOURCES, null, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L,
                        2L,
                        3L,
                        4L,
                        SAMPLE_RESOURCES,
                        new BigDecimal("-0.01"),
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L,
                        2L,
                        3L,
                        4L,
                        SAMPLE_RESOURCES,
                        new BigDecimal("5.125"),
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalActivatedEvent(
                        1L,
                        2L,
                        3L,
                        4L,
                        SAMPLE_RESOURCES,
                        new BigDecimal("1000000000000.00"),
                        null,
                        SAMPLE_TIME));
    }

    @Test
    void rentalReleasedEventAcceptsTerminatedAndExpiredWithOptionalInstanceRef() {
        InstanceRef instanceRef = new InstanceRef("instance-xyz");
        RentalReleasedEvent terminatedEvent = new RentalReleasedEvent(
                10L,
                20L,
                30L,
                40L,
                RentalStatus.TERMINATED,
                SAMPLE_RESOURCES,
                instanceRef,
                SAMPLE_TIME);
        RentalReleasedEvent expiredEvent = new RentalReleasedEvent(
                10L,
                20L,
                30L,
                40L,
                RentalStatus.EXPIRED,
                SAMPLE_RESOURCES,
                null,
                SAMPLE_TIME);

        assertEquals(10L, terminatedEvent.rentalId());
        assertEquals(20L, terminatedEvent.nodeId());
        assertEquals(30L, terminatedEvent.offerId());
        assertEquals(40L, terminatedEvent.customerId());
        assertEquals(RentalStatus.TERMINATED, terminatedEvent.finalStatus());
        assertEquals(SAMPLE_RESOURCES, terminatedEvent.releasedResources());
        assertEquals(instanceRef, terminatedEvent.instanceRef());
        assertEquals(SAMPLE_TIME, terminatedEvent.occurredAt());

        assertEquals(RentalStatus.EXPIRED, expiredEvent.finalStatus());
        assertNull(expiredEvent.instanceRef());
    }

    @Test
    void rentalReleasedEventRejectsNullOrActiveFinalStatusInvalidIdsAndNullFields() {
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L, 20L, 30L, 40L, null, SAMPLE_RESOURCES, null, SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L,
                        20L,
                        30L,
                        40L,
                        RentalStatus.ACTIVE,
                        SAMPLE_RESOURCES,
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        0L,
                        20L,
                        30L,
                        40L,
                        RentalStatus.TERMINATED,
                        SAMPLE_RESOURCES,
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L,
                        -1L,
                        30L,
                        40L,
                        RentalStatus.TERMINATED,
                        SAMPLE_RESOURCES,
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L,
                        20L,
                        null,
                        40L,
                        RentalStatus.TERMINATED,
                        SAMPLE_RESOURCES,
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L,
                        20L,
                        30L,
                        0L,
                        RentalStatus.TERMINATED,
                        SAMPLE_RESOURCES,
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L,
                        20L,
                        30L,
                        40L,
                        RentalStatus.TERMINATED,
                        null,
                        null,
                        SAMPLE_TIME));
        assertThrows(
                DomainValidationException.class,
                () -> new RentalReleasedEvent(
                        10L,
                        20L,
                        30L,
                        40L,
                        RentalStatus.TERMINATED,
                        SAMPLE_RESOURCES,
                        null,
                        null));
    }
}
