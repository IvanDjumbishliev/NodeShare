package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BestFitStrategyTest {

    private static final long OWNER_ID = 10L;

    private static final long VERSION = 0L;

    private static final long FIRST_OFFER_ID = 1L;

    private static final long SECOND_OFFER_ID = 2L;

    private static final long THIRD_OFFER_ID = 3L;

    private static final ResourceVector LARGE_NODE_CAPACITY = new ResourceVector(64, 262144, 4000);

    private static final ResourceVector LARGE_OFFER_MAXIMUM = new ResourceVector(32, 131072, 2000);

    private static final ResourceVector CONTAINER_REQUEST = new ResourceVector(2, 4096, 50);

    private static final String CHEAP_RATE = "1.0000";

    private static final String PRICEY_RATE = "9.0000";

    private final BestFitStrategy strategy = new BestFitStrategy(new OfferEligibilityPolicy());

    private final AllocationRequest containerRequest = new AllocationRequest(
            ServiceType.CONTAINER, CONTAINER_REQUEST, null);

    @Test
    void reportsBestFitStrategyType() {
        assertEquals(AllocationStrategyType.BEST_FIT, strategy.type());
    }

    @Test
    void rejectsMissingEligibilityPolicy() {
        assertThrows(DomainValidationException.class, () -> new BestFitStrategy(null));
    }

    @Test
    void scoreConstantsMatchSpecification() {
        assertEquals(8, BestFitStrategy.SCORE_SCALE);
        assertEquals(RoundingMode.HALF_UP, BestFitStrategy.SCORE_ROUNDING);
    }

    @Test
    void exactFitBeatsEveryLooserCandidateEvenWhenMoreExpensive() {
        OfferCandidate exactFit = containerCandidate(FIRST_OFFER_ID, PRICEY_RATE, CONTAINER_REQUEST);
        OfferCandidate slightlyLooser = containerCandidate(
                SECOND_OFFER_ID, CHEAP_RATE, new ResourceVector(3, 4096, 50));
        OfferCandidate muchLooser = containerCandidate(
                THIRD_OFFER_ID, CHEAP_RATE, new ResourceVector(16, 65536, 500));

        assertSame(exactFit, strategy.select(List.of(slightlyLooser, muchLooser, exactFit), containerRequest)
                .orElseThrow());
    }

    @Test
    void ramMegabyteSlackDoesNotDominateCpuCoreSlack() {
        ResourceVector twoExtraCores = new ResourceVector(4, 4096, 50);
        ResourceVector oneExtraGigabyteOfRam = new ResourceVector(2, 5120, 50);
        OfferCandidate extraCores = containerCandidate(FIRST_OFFER_ID, CHEAP_RATE, twoExtraCores);
        OfferCandidate extraRam = containerCandidate(SECOND_OFFER_ID, CHEAP_RATE, oneExtraGigabyteOfRam);

        assertSame(extraRam, strategy.select(List.of(extraCores, extraRam), containerRequest).orElseThrow());
        assertSame(extraRam, strategy.select(List.of(extraRam, extraCores), containerRequest).orElseThrow());
    }

    @Test
    void dominatedAvailableCapacityLosesRegardlessOfNodeCapacityTotals() {
        ResourceVector tightAvailable = new ResourceVector(3, 6144, 75);
        ResourceVector looseAvailable = new ResourceVector(4, 8192, 100);
        Node tightNode = onlineNode(FIRST_OFFER_ID, tightAvailable);
        Node hugeNode = onlineNode(SECOND_OFFER_ID, LARGE_NODE_CAPACITY);
        OfferCandidate tightOnSmallNode = candidateOn(
                tightNode, FIRST_OFFER_ID, CHEAP_RATE, LARGE_OFFER_MAXIMUM, tightAvailable);
        OfferCandidate looseOnHugeNode = candidateOn(
                hugeNode, SECOND_OFFER_ID, CHEAP_RATE, LARGE_OFFER_MAXIMUM, looseAvailable);

        assertSame(tightOnSmallNode, strategy.select(List.of(tightOnSmallNode, looseOnHugeNode), containerRequest)
                .orElseThrow());
        assertSame(tightOnSmallNode, strategy.select(List.of(looseOnHugeNode, tightOnSmallNode), containerRequest)
                .orElseThrow());
    }

    @Test
    void scoringUsesAvailableCapacityRatherThanNodeCapacity() {
        ResourceVector smallNodeCapacity = new ResourceVector(4, 8192, 100);
        Node roomyNodeAlmostFull = onlineNode(FIRST_OFFER_ID, LARGE_NODE_CAPACITY);
        Node smallNodeFullyFree = onlineNode(SECOND_OFFER_ID, smallNodeCapacity);
        OfferCandidate exactAvailable = candidateOn(
                roomyNodeAlmostFull, FIRST_OFFER_ID, PRICEY_RATE, LARGE_OFFER_MAXIMUM, CONTAINER_REQUEST);
        OfferCandidate looseAvailable = candidateOn(
                smallNodeFullyFree, SECOND_OFFER_ID, CHEAP_RATE, LARGE_OFFER_MAXIMUM, smallNodeCapacity);

        assertSame(exactAvailable, strategy.select(List.of(looseAvailable, exactAvailable), containerRequest)
                .orElseThrow());
    }

    @Test
    void scoringUsesAvailableCapacityRatherThanOfferMaximum() {
        ResourceVector looseAvailable = new ResourceVector(8, 16384, 200);
        Node exactAvailableNode = onlineNode(FIRST_OFFER_ID, LARGE_NODE_CAPACITY);
        Node looseAvailableNode = onlineNode(SECOND_OFFER_ID, LARGE_NODE_CAPACITY);
        OfferCandidate exactAvailableLargeMaximum = candidateOn(
                exactAvailableNode, FIRST_OFFER_ID, PRICEY_RATE, LARGE_OFFER_MAXIMUM, CONTAINER_REQUEST);
        OfferCandidate looseAvailableExactMaximum = candidateOn(
                looseAvailableNode, SECOND_OFFER_ID, CHEAP_RATE, CONTAINER_REQUEST, looseAvailable);

        assertSame(
                exactAvailableLargeMaximum,
                strategy.select(List.of(looseAvailableExactMaximum, exactAvailableLargeMaximum), containerRequest)
                        .orElseThrow());
    }

    @Test
    void storageRequestIgnoresUnrequestedCpuAndRamHeadroom() {
        AllocationRequest storageRequest = new AllocationRequest(
                ServiceType.STORAGE, new ResourceVector(0, 0, 50), null);
        OfferCandidate exactDiskWithHugeCpuRamHeadroom = storageCandidate(
                FIRST_OFFER_ID, PRICEY_RATE, new ResourceVector(64, 262144, 50));
        OfferCandidate looseDiskWithNoCpuRamHeadroom = storageCandidate(
                SECOND_OFFER_ID, CHEAP_RATE, new ResourceVector(0, 0, 100));

        assertSame(
                exactDiskWithHugeCpuRamHeadroom,
                strategy.select(List.of(looseDiskWithNoCpuRamHeadroom, exactDiskWithHugeCpuRamHeadroom), storageRequest)
                        .orElseThrow());
    }

    @Test
    void computeRequestIgnoresUnrequestedDiskHeadroom() {
        AllocationRequest computeRequest = new AllocationRequest(
                ServiceType.COMPUTE, new ResourceVector(2, 4096, 0), null);
        OfferCandidate exactCpuRamWithHugeDiskHeadroom = computeCandidate(
                FIRST_OFFER_ID, PRICEY_RATE, new ResourceVector(2, 4096, 4000));
        OfferCandidate looseCpuRamWithNoDiskHeadroom = computeCandidate(
                SECOND_OFFER_ID, CHEAP_RATE, new ResourceVector(3, 6144, 0));

        assertSame(
                exactCpuRamWithHugeDiskHeadroom,
                strategy.select(List.of(looseCpuRamWithNoDiskHeadroom, exactCpuRamWithHugeDiskHeadroom), computeRequest)
                        .orElseThrow());
    }

    @Test
    void equalScoresAreBrokenByLowestHourlyRate() {
        ResourceVector extraCores = new ResourceVector(3, 4096, 50);
        ResourceVector extraRam = new ResourceVector(2, 6144, 50);
        OfferCandidate lowIdPricier = containerCandidate(FIRST_OFFER_ID, "2.0000", extraCores);
        OfferCandidate highIdCheaper = containerCandidate(THIRD_OFFER_ID, "1.9999", extraRam);

        assertSame(highIdCheaper, strategy.select(List.of(lowIdPricier, highIdCheaper), containerRequest)
                .orElseThrow());
        assertSame(highIdCheaper, strategy.select(List.of(highIdCheaper, lowIdPricier), containerRequest)
                .orElseThrow());
    }

    @Test
    void equalScoresAndRatesAreBrokenByLowestOfferIdRegardlessOfInputOrder() {
        OfferCandidate lowestId = containerCandidate(FIRST_OFFER_ID, CHEAP_RATE, CONTAINER_REQUEST);
        OfferCandidate middleId = containerCandidate(SECOND_OFFER_ID, CHEAP_RATE, CONTAINER_REQUEST);
        OfferCandidate highestId = containerCandidate(THIRD_OFFER_ID, CHEAP_RATE, CONTAINER_REQUEST);
        List<OfferCandidate> ascending = new ArrayList<>(List.of(lowestId, middleId, highestId));
        List<OfferCandidate> descending = new ArrayList<>(ascending);
        Collections.reverse(descending);

        assertSame(lowestId, strategy.select(ascending, containerRequest).orElseThrow());
        assertSame(lowestId, strategy.select(descending, containerRequest).orElseThrow());
        assertSame(lowestId, strategy.select(List.of(middleId, highestId, lowestId), containerRequest).orElseThrow());
    }

    @Test
    void ineligibleExactFitIsSkipped() {
        OfferCandidate offlineExactFit = candidate(
                FIRST_OFFER_ID, NodeStatus.OFFLINE, true, CHEAP_RATE, CONTAINER_REQUEST);
        OfferCandidate disabledExactFit = candidate(
                SECOND_OFFER_ID, NodeStatus.ONLINE, false, CHEAP_RATE, CONTAINER_REQUEST);
        OfferCandidate eligibleLooser = containerCandidate(
                THIRD_OFFER_ID, PRICEY_RATE, new ResourceVector(8, 16384, 200));

        assertSame(
                eligibleLooser,
                strategy.select(List.of(offlineExactFit, disabledExactFit, eligibleLooser), containerRequest)
                        .orElseThrow());
    }

    @Test
    void returnsEmptyForNoCandidatesAndForAllIneligibleCandidates() {
        OfferCandidate offline = candidate(FIRST_OFFER_ID, NodeStatus.OFFLINE, true, CHEAP_RATE, CONTAINER_REQUEST);
        OfferCandidate disabled = candidate(SECOND_OFFER_ID, NodeStatus.ONLINE, false, CHEAP_RATE, CONTAINER_REQUEST);

        assertTrue(strategy.select(List.of(), containerRequest).isEmpty());
        assertTrue(strategy.select(List.of(offline, disabled), containerRequest).isEmpty());
    }

    @Test
    void doesNotMutateInputCandidates() {
        OfferCandidate looser = containerCandidate(FIRST_OFFER_ID, CHEAP_RATE, new ResourceVector(8, 16384, 200));
        OfferCandidate exact = containerCandidate(SECOND_OFFER_ID, CHEAP_RATE, CONTAINER_REQUEST);
        List<OfferCandidate> input = new ArrayList<>(List.of(looser, exact));

        strategy.select(input, containerRequest);

        assertEquals(List.of(looser, exact), input);
    }

    @Test
    void rejectsNullCandidatesRequestAndElements() {
        OfferCandidate eligible = containerCandidate(FIRST_OFFER_ID, CHEAP_RATE, CONTAINER_REQUEST);
        List<OfferCandidate> candidatesWithNullElement = Arrays.asList(eligible, null);

        assertThrows(DomainValidationException.class, () -> strategy.select(null, containerRequest));
        assertThrows(DomainValidationException.class, () -> strategy.select(List.of(eligible), null));
        assertThrows(
                DomainValidationException.class,
                () -> strategy.select(candidatesWithNullElement, containerRequest));
    }

    private static Node onlineNode(long nodeId, ResourceVector capacity) {
        return Node.reconstitute(nodeId, OWNER_ID, capacity, NodeStatus.ONLINE, VERSION);
    }

    private static OfferCandidate candidateOn(
            Node node,
            long offerId,
            String hourlyRate,
            ResourceVector offerMaximum,
            ResourceVector availableCapacity) {
        Offer offer = Offer.reconstitute(
                offerId, node.id(), ServiceType.CONTAINER, new BigDecimal(hourlyRate), offerMaximum, true);
        return new OfferCandidate(offer, node, availableCapacity);
    }

    private static OfferCandidate candidate(
            long offerId,
            NodeStatus nodeStatus,
            boolean offerEnabled,
            String hourlyRate,
            ResourceVector availableCapacity) {
        Node node = Node.reconstitute(offerId, OWNER_ID, LARGE_NODE_CAPACITY, nodeStatus, VERSION);
        Offer offer = Offer.reconstitute(
                offerId,
                offerId,
                ServiceType.CONTAINER,
                new BigDecimal(hourlyRate),
                LARGE_OFFER_MAXIMUM,
                offerEnabled);
        return new OfferCandidate(offer, node, availableCapacity);
    }

    private static OfferCandidate containerCandidate(
            long offerId, String hourlyRate, ResourceVector availableCapacity) {
        return candidate(offerId, NodeStatus.ONLINE, true, hourlyRate, availableCapacity);
    }

    private static OfferCandidate storageCandidate(
            long offerId, String hourlyRate, ResourceVector availableCapacity) {
        return candidateOfType(offerId, ServiceType.STORAGE, hourlyRate, availableCapacity);
    }

    private static OfferCandidate computeCandidate(
            long offerId, String hourlyRate, ResourceVector availableCapacity) {
        return candidateOfType(offerId, ServiceType.COMPUTE, hourlyRate, availableCapacity);
    }

    private static OfferCandidate candidateOfType(
            long offerId, ServiceType serviceType, String hourlyRate, ResourceVector availableCapacity) {
        Node node = onlineNode(offerId, LARGE_NODE_CAPACITY);
        Offer offer = Offer.reconstitute(
                offerId, offerId, serviceType, new BigDecimal(hourlyRate), LARGE_OFFER_MAXIMUM, true);
        return new OfferCandidate(offer, node, availableCapacity);
    }
}
