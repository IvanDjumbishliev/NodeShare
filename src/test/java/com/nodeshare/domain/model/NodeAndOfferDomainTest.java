package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InsufficientCapacityException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeAndOfferDomainTest {

    @Test
    void nodeRegisterDefaultsToOnlineZeroVersionAndAllowsZeroCapacity() {
        Node defaultNode = Node.register(10L, ResourceVector.ZERO);
        Node offlineNode = Node.register(10L, new ResourceVector(4, 8192, 100), NodeStatus.OFFLINE);

        assertNull(defaultNode.id());
        assertEquals(10L, defaultNode.ownerId());
        assertEquals(ResourceVector.ZERO, defaultNode.capacity());
        assertEquals(NodeStatus.ONLINE, defaultNode.status());
        assertTrue(defaultNode.isOnline());
        assertEquals(0L, defaultNode.version());

        assertEquals(NodeStatus.OFFLINE, offlineNode.status());
        assertFalse(offlineNode.isOnline());
        assertEquals(0L, offlineNode.version());
    }

    @Test
    void nodeRegisterAndReconstituteValidateIdentifiersNullFieldsAndVersion() {
        ResourceVector capacity = new ResourceVector(8, 16384, 500);

        Node reconstituted = Node.reconstitute(5L, 10L, capacity, NodeStatus.ONLINE, 3L);
        assertEquals(5L, reconstituted.id());
        assertEquals(3L, reconstituted.version());

        assertThrows(DomainValidationException.class, () -> Node.register(null, capacity));
        assertThrows(DomainValidationException.class, () -> Node.register(0L, capacity));
        assertThrows(DomainValidationException.class, () -> Node.register(-1L, capacity));
        assertThrows(DomainValidationException.class, () -> Node.register(10L, null));
        assertThrows(DomainValidationException.class, () -> Node.register(10L, capacity, null));

        assertThrows(
                DomainValidationException.class,
                () -> Node.reconstitute(null, 10L, capacity, NodeStatus.ONLINE, 0L));
        assertThrows(
                DomainValidationException.class,
                () -> Node.reconstitute(0L, 10L, capacity, NodeStatus.ONLINE, 0L));
        assertThrows(
                DomainValidationException.class,
                () -> Node.reconstitute(-1L, 10L, capacity, NodeStatus.ONLINE, 0L));
        assertThrows(
                DomainValidationException.class,
                () -> Node.reconstitute(5L, 10L, capacity, NodeStatus.ONLINE, -1L));
    }

    @Test
    void nodeOwnershipChecksAcceptOwnerAndRejectNullOrDifferentUser() {
        Node node = Node.reconstitute(5L, 10L, new ResourceVector(4, 4096, 100), NodeStatus.ONLINE, 0L);

        assertTrue(node.isOwnedBy(10L));
        assertFalse(node.isOwnedBy(99L));
        assertFalse(node.isOwnedBy(null));

        assertDoesNotThrow(() -> node.requireOwnedBy(10L));
        assertThrows(DomainValidationException.class, () -> node.requireOwnedBy(null));
        assertThrows(UnauthorizedOperationException.class, () -> node.requireOwnedBy(99L));
    }

    @Test
    void nodeAvailableCapacitySubtractsAllocatedAndRejectsOverflowOrNull() {
        Node node = Node.register(10L, new ResourceVector(8, 16384, 200));

        assertEquals(
                new ResourceVector(5, 12288, 150),
                node.availableCapacity(new ResourceVector(3, 4096, 50)));
        assertEquals(
                ResourceVector.ZERO,
                node.availableCapacity(new ResourceVector(8, 16384, 200)));

        assertThrows(
                InsufficientCapacityException.class,
                () -> node.availableCapacity(new ResourceVector(9, 16384, 200)));
        assertThrows(DomainValidationException.class, () -> node.availableCapacity(null));
    }

    @Test
    void nodeCanAccommodateEvaluatesRemainingCapacityAndRejectsNullArguments() {
        Node node = Node.register(10L, new ResourceVector(8, 16384, 200));
        ResourceVector allocated = new ResourceVector(6, 12288, 150);

        assertTrue(node.canAccommodate(new ResourceVector(2, 4096, 50), allocated));
        assertFalse(node.canAccommodate(new ResourceVector(3, 4096, 50), allocated));
        assertFalse(node.canAccommodate(
                new ResourceVector(1, 1024, 10),
                new ResourceVector(9, 16384, 200)));

        assertThrows(DomainValidationException.class, () -> node.canAccommodate(null, allocated));
        assertThrows(
                DomainValidationException.class,
                () -> node.canAccommodate(new ResourceVector(1, 1024, 10), null));
    }

    @Test
    void nodeUpdateCapacityAllowsShrinkToExactAllocatedAndRejectsShrinkBelowAllocated() {
        Node node = Node.register(10L, new ResourceVector(8, 16384, 200));
        ResourceVector allocated = new ResourceVector(4, 8192, 100);

        node.updateCapacity(allocated, allocated);
        assertEquals(allocated, node.capacity());

        assertThrows(
                InsufficientCapacityException.class,
                () -> node.updateCapacity(new ResourceVector(3, 8192, 100), allocated));
        assertEquals(allocated, node.capacity());

        assertThrows(DomainValidationException.class, () -> node.updateCapacity(null, allocated));
        assertThrows(
                DomainValidationException.class,
                () -> node.updateCapacity(new ResourceVector(8, 16384, 200), null));
    }

    @Test
    void nodeChangeStatusUpdatesAvailabilityAndRejectsNull() {
        Node node = Node.register(10L, new ResourceVector(4, 4096, 50));

        node.changeStatus(NodeStatus.OFFLINE);
        assertEquals(NodeStatus.OFFLINE, node.status());
        assertFalse(node.isOnline());

        node.changeStatus(NodeStatus.ONLINE);
        assertEquals(NodeStatus.ONLINE, node.status());
        assertTrue(node.isOnline());

        assertThrows(DomainValidationException.class, () -> node.changeStatus(null));
    }

    @Test
    void offerPublishEnablesOfferValidatesServiceTypeAndAllowsZeroRateAndOptionalStorageCpuRam() {
        Offer freeDiskOnlyStorage = Offer.publish(
                12L,
                ServiceType.STORAGE,
                BigDecimal.ZERO,
                new ResourceVector(0, 0, 100));
        Offer storageWithCpuAndRam = Offer.publish(
                12L,
                ServiceType.STORAGE,
                new BigDecimal("0.25"),
                new ResourceVector(2, 2048, 100));

        assertNull(freeDiskOnlyStorage.id());
        assertEquals(12L, freeDiskOnlyStorage.nodeId());
        assertEquals(ServiceType.STORAGE, freeDiskOnlyStorage.serviceType());
        assertEquals(new BigDecimal("0.0000"), freeDiskOnlyStorage.hourlyRate());
        assertTrue(freeDiskOnlyStorage.isEnabled());
        assertEquals(new ResourceVector(2, 2048, 100), storageWithCpuAndRam.maxResources());

        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(
                        12L,
                        ServiceType.CONTAINER,
                        BigDecimal.ONE,
                        new ResourceVector(2, 1024, 0)));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(
                        12L,
                        ServiceType.STORAGE,
                        BigDecimal.ONE,
                        new ResourceVector(2, 1024, 0)));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(
                        12L,
                        ServiceType.COMPUTE,
                        BigDecimal.ONE,
                        new ResourceVector(2, 0, 50)));
    }

    @Test
    void offerPublishValidatesHourlyRateBoundariesScaleAndRequiredArguments() {
        ResourceVector validResources = new ResourceVector(4, 4096, 80);
        Offer maxRateOffer = Offer.publish(
                12L,
                ServiceType.VPS,
                Offer.MAX_HOURLY_RATE,
                validResources);

        assertEquals(new BigDecimal("99999999.9999"), maxRateOffer.hourlyRate());

        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(null, ServiceType.VPS, BigDecimal.ONE, validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(0L, ServiceType.VPS, BigDecimal.ONE, validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(-1L, ServiceType.VPS, BigDecimal.ONE, validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(12L, null, BigDecimal.ONE, validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(12L, ServiceType.VPS, null, validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(12L, ServiceType.VPS, BigDecimal.ONE, null));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(
                        12L,
                        ServiceType.VPS,
                        new BigDecimal("-0.0001"),
                        validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(
                        12L,
                        ServiceType.VPS,
                        new BigDecimal("100000000.0000"),
                        validResources));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.publish(
                        12L,
                        ServiceType.VPS,
                        new BigDecimal("1.12345"),
                        validResources));
    }

    @Test
    void offerReconstituteValidatesPositiveIdAndDoesNotRejectStoredZeroResources() {
        Offer storedZeroOffer = Offer.reconstitute(
                20L,
                12L,
                ServiceType.CONTAINER,
                new BigDecimal("2.5000"),
                ResourceVector.ZERO,
                false);

        assertEquals(20L, storedZeroOffer.id());
        assertEquals(ResourceVector.ZERO, storedZeroOffer.maxResources());
        assertFalse(storedZeroOffer.isEnabled());

        assertThrows(
                DomainValidationException.class,
                () -> Offer.reconstitute(
                        null,
                        12L,
                        ServiceType.CONTAINER,
                        BigDecimal.ONE,
                        ResourceVector.ZERO,
                        true));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.reconstitute(
                        0L,
                        12L,
                        ServiceType.CONTAINER,
                        BigDecimal.ONE,
                        ResourceVector.ZERO,
                        true));
        assertThrows(
                DomainValidationException.class,
                () -> Offer.reconstitute(
                        -1L,
                        12L,
                        ServiceType.CONTAINER,
                        BigDecimal.ONE,
                        ResourceVector.ZERO,
                        true));
    }

    @Test
    void offerAcceptsRequestRequiresEnabledSupportedShapeAndMaxResourcesFit() {
        Offer containerOffer = Offer.publish(
                12L,
                ServiceType.CONTAINER,
                new BigDecimal("1.5000"),
                new ResourceVector(4, 4096, 80));

        assertTrue(containerOffer.acceptsRequest(new ResourceVector(2, 2048, 40)));
        assertTrue(containerOffer.acceptsRequest(new ResourceVector(4, 4096, 80)));
        assertFalse(containerOffer.acceptsRequest(new ResourceVector(4, 4096, 0)));
        assertFalse(containerOffer.acceptsRequest(new ResourceVector(5, 2048, 40)));
        assertThrows(DomainValidationException.class, () -> containerOffer.acceptsRequest(null));

        containerOffer.disable();
        assertFalse(containerOffer.acceptsRequest(new ResourceVector(2, 2048, 40)));
    }

    @Test
    void offerFitsWithinNodeCapacityComparesOfferMaximumAgainstNodeCapacity() {
        Offer offer = Offer.publish(
                12L,
                ServiceType.COMPUTE,
                new BigDecimal("3.0000"),
                new ResourceVector(4, 8192, 0));

        assertTrue(offer.fitsWithinNodeCapacity(new ResourceVector(4, 8192, 0)));
        assertTrue(offer.fitsWithinNodeCapacity(new ResourceVector(8, 16384, 100)));
        assertFalse(offer.fitsWithinNodeCapacity(new ResourceVector(2, 8192, 100)));
        assertThrows(DomainValidationException.class, () -> offer.fitsWithinNodeCapacity(null));
    }

    @Test
    void offerMutatorsUpdateHourlyRateMaxResourcesAndEnabledState() {
        Offer offer = Offer.publish(
                12L,
                ServiceType.COMPUTE,
                new BigDecimal("1.0000"),
                new ResourceVector(2, 2048, 0));

        offer.updateHourlyRate(new BigDecimal("4.25"));
        assertEquals(new BigDecimal("4.2500"), offer.hourlyRate());
        assertThrows(
                DomainValidationException.class,
                () -> offer.updateHourlyRate(new BigDecimal("-1.0000")));

        offer.updateMaxResources(new ResourceVector(8, 16384, 50));
        assertEquals(new ResourceVector(8, 16384, 50), offer.maxResources());
        assertThrows(
                DomainValidationException.class,
                () -> offer.updateMaxResources(new ResourceVector(0, 16384, 50)));
        assertThrows(DomainValidationException.class, () -> offer.updateMaxResources(null));

        offer.disable();
        assertFalse(offer.isEnabled());
        offer.enable();
        assertTrue(offer.isEnabled());
        offer.setEnabled(false);
        assertFalse(offer.isEnabled());
    }
}
