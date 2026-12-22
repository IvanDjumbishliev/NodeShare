package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfferEligibilityPolicyTest {

    private static final long NODE_ID = 100L;

    private static final long OFFER_ID = 200L;

    private static final long OWNER_ID = 10L;

    private static final long OTHER_OWNER_ID = 11L;

    private static final long OTHER_NODE_ID = 101L;

    private static final long VERSION = 0L;

    private static final ResourceVector NODE_CAPACITY = new ResourceVector(16, 65536, 1000);

    private static final ResourceVector OFFER_MAXIMUM = new ResourceVector(8, 16384, 500);

    private static final ResourceVector REQUESTED_RESOURCES = new ResourceVector(2, 4096, 50);

    private static final String OFFER_RATE = "0.5000";

    private final OfferEligibilityPolicy policy = new OfferEligibilityPolicy();

    @Test
    void eligibleCandidatePassesAllRules() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);
        AllocationRequest request = containerRequest(REQUESTED_RESOURCES, "1.0000");

        assertTrue(policy.isEligible(candidate, request));
    }

    @Test
    void offlineNodeIsNotEligible() {
        OfferCandidate candidate = containerCandidate(NodeStatus.OFFLINE, true, OFFER_RATE, NODE_CAPACITY);

        assertFalse(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, null)));
    }

    @Test
    void disabledOfferIsNotEligible() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, false, OFFER_RATE, NODE_CAPACITY);

        assertFalse(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, null)));
    }

    @Test
    void offerOfAnotherServiceTypeIsNotEligible() {
        Node node = onlineNode(NODE_ID, OWNER_ID, NODE_CAPACITY);
        Offer virtualServerOffer = reconstitutedOffer(
                OFFER_ID, NODE_ID, ServiceType.VPS, OFFER_RATE, OFFER_MAXIMUM, true);
        OfferCandidate candidate = new OfferCandidate(virtualServerOffer, node, NODE_CAPACITY);

        assertFalse(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, null)));
    }

    @Test
    void resourcesUnsuitableForServiceTypeAreNotEligible() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);
        ResourceVector containerRequestMissingDisk = new ResourceVector(2, 4096, 0);

        assertFalse(policy.isEligible(candidate, containerRequest(containerRequestMissingDisk, null)));
    }

    @Test
    void requestExceedingOfferMaximumIsNotEligible() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);
        ResourceVector exceedsOfferMaximum = new ResourceVector(9, 4096, 50);

        assertFalse(policy.isEligible(candidate, containerRequest(exceedsOfferMaximum, null)));
    }

    @Test
    void requestExceedingAvailableCapacityIsNotEligibleEvenWhenNodeCapacityAndOfferMaximumSuffice() {
        ResourceVector scarceAvailableCapacity = new ResourceVector(1, 1024, 10);
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, scarceAvailableCapacity);

        assertTrue(REQUESTED_RESOURCES.fitsWithin(candidate.node().capacity()));
        assertTrue(REQUESTED_RESOURCES.fitsWithin(candidate.offer().maxResources()));
        assertFalse(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, null)));
    }

    @Test
    void offerAboveMaximumHourlyRateIsNotEligible() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, "0.5001", NODE_CAPACITY);

        assertFalse(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, "0.5000")));
    }

    @Test
    void missingMaximumHourlyRateAcceptsAnyOfferRate() {
        OfferCandidate expensiveCandidate = containerCandidate(
                NodeStatus.ONLINE, true, Offer.MAX_HOURLY_RATE.toPlainString(), NODE_CAPACITY);

        assertTrue(policy.isEligible(expensiveCandidate, containerRequest(REQUESTED_RESOURCES, null)));
    }

    @Test
    void offerRateEqualToMaximumHourlyRateIsEligible() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);

        assertTrue(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, "0.5000")));
        assertTrue(policy.isEligible(candidate, containerRequest(REQUESTED_RESOURCES, "0.5")));
    }

    @Test
    void storageRequestWithOptionalCpuAndRamIsEligibleWhenDiskIsPositive() {
        ResourceVector storageMaximum = new ResourceVector(4, 8192, 500);
        Node node = onlineNode(NODE_ID, OWNER_ID, NODE_CAPACITY);
        Offer storageOffer = reconstitutedOffer(
                OFFER_ID, NODE_ID, ServiceType.STORAGE, OFFER_RATE, storageMaximum, true);
        OfferCandidate candidate = new OfferCandidate(storageOffer, node, NODE_CAPACITY);
        AllocationRequest diskOnlyRequest = new AllocationRequest(
                ServiceType.STORAGE, new ResourceVector(0, 0, 50), null);
        AllocationRequest diskWithCpuAndRamRequest = new AllocationRequest(
                ServiceType.STORAGE, new ResourceVector(2, 1024, 50), null);

        assertTrue(policy.isEligible(candidate, diskOnlyRequest));
        assertTrue(policy.isEligible(candidate, diskWithCpuAndRamRequest));
    }

    @Test
    void nodeOwnerDoesNotInfluenceEligibility() {
        OfferCandidate firstOwnerCandidate = candidateOwnedBy(OWNER_ID);
        OfferCandidate secondOwnerCandidate = candidateOwnedBy(OTHER_OWNER_ID);
        AllocationRequest request = containerRequest(REQUESTED_RESOURCES, null);

        assertTrue(policy.isEligible(firstOwnerCandidate, request));
        assertTrue(policy.isEligible(secondOwnerCandidate, request));
    }

    @Test
    void isEligibleRejectsNullCandidateAndNullRequest() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);
        AllocationRequest request = containerRequest(REQUESTED_RESOURCES, null);

        assertThrows(DomainValidationException.class, () -> policy.isEligible(null, request));
        assertThrows(DomainValidationException.class, () -> policy.isEligible(candidate, null));
    }

    @Test
    void allocationRequestRejectsMissingServiceTypeAndUnusableResources() {
        assertThrows(
                DomainValidationException.class,
                () -> new AllocationRequest(null, REQUESTED_RESOURCES, null));
        assertThrows(
                DomainValidationException.class,
                () -> new AllocationRequest(ServiceType.CONTAINER, null, null));
        assertThrows(
                DomainValidationException.class,
                () -> new AllocationRequest(ServiceType.CONTAINER, ResourceVector.ZERO, null));
    }

    @Test
    void allocationRequestRejectsInvalidMaximumHourlyRate() {
        assertThrows(
                DomainValidationException.class,
                () -> new AllocationRequest(ServiceType.CONTAINER, REQUESTED_RESOURCES, new BigDecimal("-0.0001")));
        assertThrows(
                DomainValidationException.class,
                () -> new AllocationRequest(
                        ServiceType.CONTAINER, REQUESTED_RESOURCES, new BigDecimal("100000000.0000")));
        assertThrows(
                DomainValidationException.class,
                () -> new AllocationRequest(ServiceType.CONTAINER, REQUESTED_RESOURCES, new BigDecimal("1.00001")));
    }

    @Test
    void allocationRequestAcceptsBoundaryRatesAndNormalizesScale() {
        AllocationRequest freeRequest = containerRequest(REQUESTED_RESOURCES, "0");
        AllocationRequest ceilingRequest = new AllocationRequest(
                ServiceType.CONTAINER, REQUESTED_RESOURCES, Offer.MAX_HOURLY_RATE);

        assertEquals(new BigDecimal("0.0000"), freeRequest.maxHourlyRate());
        assertEquals(Offer.MAX_HOURLY_RATE, ceilingRequest.maxHourlyRate());
    }

    @Test
    void offerCandidateRejectsMissingParts() {
        Node node = onlineNode(NODE_ID, OWNER_ID, NODE_CAPACITY);
        Offer offer = reconstitutedOffer(OFFER_ID, NODE_ID, ServiceType.CONTAINER, OFFER_RATE, OFFER_MAXIMUM, true);

        assertThrows(DomainValidationException.class, () -> new OfferCandidate(null, node, NODE_CAPACITY));
        assertThrows(DomainValidationException.class, () -> new OfferCandidate(offer, null, NODE_CAPACITY));
        assertThrows(DomainValidationException.class, () -> new OfferCandidate(offer, node, null));
    }

    @Test
    void offerCandidateRejectsNotPersistedOfferOrNode() {
        Node persistedNode = onlineNode(NODE_ID, OWNER_ID, NODE_CAPACITY);
        Node unsavedNode = Node.register(OWNER_ID, NODE_CAPACITY);
        Offer persistedOffer = reconstitutedOffer(
                OFFER_ID, NODE_ID, ServiceType.CONTAINER, OFFER_RATE, OFFER_MAXIMUM, true);
        Offer unsavedOffer = Offer.publish(
                NODE_ID, ServiceType.CONTAINER, new BigDecimal(OFFER_RATE), OFFER_MAXIMUM);

        assertThrows(
                DomainValidationException.class,
                () -> new OfferCandidate(unsavedOffer, persistedNode, NODE_CAPACITY));
        assertThrows(
                DomainValidationException.class,
                () -> new OfferCandidate(persistedOffer, unsavedNode, NODE_CAPACITY));
    }

    @Test
    void offerCandidateRejectsOfferHostedOnAnotherNode() {
        Node otherNode = onlineNode(OTHER_NODE_ID, OWNER_ID, NODE_CAPACITY);
        Offer offer = reconstitutedOffer(OFFER_ID, NODE_ID, ServiceType.CONTAINER, OFFER_RATE, OFFER_MAXIMUM, true);

        assertThrows(DomainValidationException.class, () -> new OfferCandidate(offer, otherNode, NODE_CAPACITY));
    }

    @Test
    void offerCandidateRejectsAvailableCapacityAboveNodeCapacity() {
        Node node = onlineNode(NODE_ID, OWNER_ID, NODE_CAPACITY);
        Offer offer = reconstitutedOffer(OFFER_ID, NODE_ID, ServiceType.CONTAINER, OFFER_RATE, OFFER_MAXIMUM, true);
        ResourceVector exceedsNodeCapacity = new ResourceVector(17, 65536, 1000);

        assertThrows(DomainValidationException.class, () -> new OfferCandidate(offer, node, exceedsNodeCapacity));
    }

    @Test
    void filterEligibleRejectsNullListRequestAndElement() {
        OfferCandidate candidate = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);
        AllocationRequest request = containerRequest(REQUESTED_RESOURCES, null);
        List<OfferCandidate> candidatesWithNullElement = Arrays.asList(candidate, null);

        assertThrows(DomainValidationException.class, () -> policy.filterEligible(null, request));
        assertThrows(DomainValidationException.class, () -> policy.filterEligible(List.of(candidate), null));
        assertThrows(
                DomainValidationException.class,
                () -> policy.filterEligible(candidatesWithNullElement, request));
    }

    @Test
    void filterEligibleKeepsEligibleCandidatesInOrderWithoutMutatingInput() {
        OfferCandidate firstEligible = containerCandidate(NodeStatus.ONLINE, true, OFFER_RATE, NODE_CAPACITY);
        OfferCandidate offline = containerCandidate(NodeStatus.OFFLINE, true, OFFER_RATE, NODE_CAPACITY);
        OfferCandidate secondEligible = containerCandidate(NodeStatus.ONLINE, true, "0.2500", NODE_CAPACITY);
        List<OfferCandidate> input = new ArrayList<>(List.of(firstEligible, offline, secondEligible));
        List<OfferCandidate> inputSnapshot = List.copyOf(input);

        List<OfferCandidate> eligible = policy.filterEligible(input, containerRequest(REQUESTED_RESOURCES, null));

        assertEquals(2, eligible.size());
        assertSame(firstEligible, eligible.get(0));
        assertSame(secondEligible, eligible.get(1));
        assertEquals(inputSnapshot, input);
        assertThrows(UnsupportedOperationException.class, () -> eligible.add(offline));
    }

    @Test
    void filterEligibleReturnsEmptyListWhenNothingIsEligible() {
        OfferCandidate offline = containerCandidate(NodeStatus.OFFLINE, true, OFFER_RATE, NODE_CAPACITY);

        assertTrue(policy.filterEligible(List.of(offline), containerRequest(REQUESTED_RESOURCES, null)).isEmpty());
        assertTrue(policy.filterEligible(List.of(), containerRequest(REQUESTED_RESOURCES, null)).isEmpty());
    }

    private static Node onlineNode(long nodeId, long ownerId, ResourceVector capacity) {
        return Node.reconstitute(nodeId, ownerId, capacity, NodeStatus.ONLINE, VERSION);
    }

    private static Offer reconstitutedOffer(
            long offerId,
            long nodeId,
            ServiceType serviceType,
            String hourlyRate,
            ResourceVector maxResources,
            boolean enabled) {
        return Offer.reconstitute(offerId, nodeId, serviceType, new BigDecimal(hourlyRate), maxResources, enabled);
    }

    private static OfferCandidate containerCandidate(
            NodeStatus nodeStatus,
            boolean offerEnabled,
            String hourlyRate,
            ResourceVector availableCapacity) {
        Node node = Node.reconstitute(NODE_ID, OWNER_ID, NODE_CAPACITY, nodeStatus, VERSION);
        Offer offer = reconstitutedOffer(
                OFFER_ID, NODE_ID, ServiceType.CONTAINER, hourlyRate, OFFER_MAXIMUM, offerEnabled);
        return new OfferCandidate(offer, node, availableCapacity);
    }

    private static OfferCandidate candidateOwnedBy(long ownerId) {
        Node node = onlineNode(NODE_ID, ownerId, NODE_CAPACITY);
        Offer offer = reconstitutedOffer(OFFER_ID, NODE_ID, ServiceType.CONTAINER, OFFER_RATE, OFFER_MAXIMUM, true);
        return new OfferCandidate(offer, node, NODE_CAPACITY);
    }

    private static AllocationRequest containerRequest(ResourceVector requestedResources, String maxHourlyRate) {
        BigDecimal rate = maxHourlyRate == null ? null : new BigDecimal(maxHourlyRate);
        return new AllocationRequest(ServiceType.CONTAINER, requestedResources, rate);
    }
}
