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
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheapestStrategyTest {

    private static final long OWNER_ID = 10L;

    private static final long VERSION = 0L;

    private static final long FIRST_OFFER_ID = 1L;

    private static final long SECOND_OFFER_ID = 2L;

    private static final long THIRD_OFFER_ID = 3L;

    private static final ResourceVector NODE_CAPACITY = new ResourceVector(16, 65536, 1000);

    private static final ResourceVector OFFER_MAXIMUM = new ResourceVector(8, 16384, 500);

    private static final ResourceVector REQUESTED_RESOURCES = new ResourceVector(2, 4096, 50);

    private final CheapestStrategy strategy = new CheapestStrategy(new OfferEligibilityPolicy());

    private final AllocationRequest request = new AllocationRequest(
            ServiceType.CONTAINER, REQUESTED_RESOURCES, null);

    @Test
    void reportsCheapestStrategyType() {
        assertEquals(AllocationStrategyType.CHEAPEST, strategy.type());
    }

    @Test
    void rejectsMissingEligibilityPolicy() {
        assertThrows(DomainValidationException.class, () -> new CheapestStrategy(null));
    }

    @Test
    void picksOfferWithLowestHourlyRate() {
        OfferCandidate expensive = candidate(FIRST_OFFER_ID, "3.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate cheapest = candidate(SECOND_OFFER_ID, "1.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate middle = candidate(THIRD_OFFER_ID, "2.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);

        Optional<OfferCandidate> selected = strategy.select(List.of(expensive, cheapest, middle), request);

        assertSame(cheapest, selected.orElseThrow());
    }

    @Test
    void skipsCheaperOfflineCandidate() {
        OfferCandidate cheaperOffline = candidate(FIRST_OFFER_ID, "0.1000", NodeStatus.OFFLINE, true, NODE_CAPACITY);
        OfferCandidate pricierOnline = candidate(SECOND_OFFER_ID, "5.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);

        Optional<OfferCandidate> selected = strategy.select(List.of(cheaperOffline, pricierOnline), request);

        assertSame(pricierOnline, selected.orElseThrow());
    }

    @Test
    void skipsCheaperDisabledOffer() {
        OfferCandidate cheaperDisabled = candidate(FIRST_OFFER_ID, "0.1000", NodeStatus.ONLINE, false, NODE_CAPACITY);
        OfferCandidate pricierEnabled = candidate(SECOND_OFFER_ID, "5.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);

        Optional<OfferCandidate> selected = strategy.select(List.of(cheaperDisabled, pricierEnabled), request);

        assertSame(pricierEnabled, selected.orElseThrow());
    }

    @Test
    void skipsCheaperCandidateWithoutEnoughAvailableCapacity() {
        ResourceVector lowCapacity = new ResourceVector(1, 1024, 10);
        OfferCandidate cheaperButFull = candidate(FIRST_OFFER_ID, "0.1000", NodeStatus.ONLINE, true, lowCapacity);
        OfferCandidate pricierWithRoom = candidate(SECOND_OFFER_ID, "5.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);

        Optional<OfferCandidate> selected = strategy.select(List.of(cheaperButFull, pricierWithRoom), request);

        assertSame(pricierWithRoom, selected.orElseThrow());
    }

    @Test
    void supportsZeroPricedOffer() {
        OfferCandidate paid = candidate(FIRST_OFFER_ID, "0.0001", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate free = candidate(SECOND_OFFER_ID, "0.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);

        Optional<OfferCandidate> selected = strategy.select(List.of(paid, free), request);

        assertSame(free, selected.orElseThrow());
    }

    @Test
    void breaksEqualRateTiesByLowestOfferIdRegardlessOfListOrder() {
        OfferCandidate lowestId = candidate(FIRST_OFFER_ID, "2.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate middleId = candidate(SECOND_OFFER_ID, "2.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate highestId = candidate(THIRD_OFFER_ID, "2.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        List<OfferCandidate> ascending = new ArrayList<>(List.of(lowestId, middleId, highestId));
        List<OfferCandidate> descending = new ArrayList<>(ascending);
        Collections.reverse(descending);
        List<OfferCandidate> shuffled = List.of(middleId, highestId, lowestId);

        assertSame(lowestId, strategy.select(ascending, request).orElseThrow());
        assertSame(lowestId, strategy.select(descending, request).orElseThrow());
        assertSame(lowestId, strategy.select(shuffled, request).orElseThrow());
    }

    @Test
    void rateTakesPrecedenceOverOfferId() {
        OfferCandidate lowIdPricier = candidate(FIRST_OFFER_ID, "2.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate highIdCheaper = candidate(THIRD_OFFER_ID, "1.9999", NodeStatus.ONLINE, true, NODE_CAPACITY);

        Optional<OfferCandidate> selected = strategy.select(List.of(lowIdPricier, highIdCheaper), request);

        assertSame(highIdCheaper, selected.orElseThrow());
    }

    @Test
    void returnsEmptyForNoCandidatesAndForAllIneligibleCandidates() {
        OfferCandidate offline = candidate(FIRST_OFFER_ID, "1.0000", NodeStatus.OFFLINE, true, NODE_CAPACITY);
        OfferCandidate disabled = candidate(SECOND_OFFER_ID, "1.0000", NodeStatus.ONLINE, false, NODE_CAPACITY);

        assertTrue(strategy.select(List.of(), request).isEmpty());
        assertTrue(strategy.select(List.of(offline, disabled), request).isEmpty());
    }

    @Test
    void doesNotMutateInputCandidates() {
        OfferCandidate first = candidate(FIRST_OFFER_ID, "2.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        OfferCandidate second = candidate(SECOND_OFFER_ID, "1.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        List<OfferCandidate> input = new ArrayList<>(List.of(first, second));

        strategy.select(input, request);

        assertEquals(List.of(first, second), input);
    }

    @Test
    void rejectsNullCandidatesRequestAndElements() {
        OfferCandidate eligible = candidate(FIRST_OFFER_ID, "1.0000", NodeStatus.ONLINE, true, NODE_CAPACITY);
        List<OfferCandidate> candidatesWithNullElement = Arrays.asList(eligible, null);

        assertThrows(DomainValidationException.class, () -> strategy.select(null, request));
        assertThrows(DomainValidationException.class, () -> strategy.select(List.of(eligible), null));
        assertThrows(DomainValidationException.class, () -> strategy.select(candidatesWithNullElement, request));
    }

    private static OfferCandidate candidate(
            long offerId,
            String hourlyRate,
            NodeStatus nodeStatus,
            boolean offerEnabled,
            ResourceVector availableCapacity) {
        Node node = Node.reconstitute(offerId, OWNER_ID, NODE_CAPACITY, nodeStatus, VERSION);
        Offer offer = Offer.reconstitute(
                offerId,
                node.id(),
                ServiceType.CONTAINER,
                new BigDecimal(hourlyRate),
                OFFER_MAXIMUM,
                offerEnabled);
        return new OfferCandidate(offer, node, availableCapacity);
    }
}
