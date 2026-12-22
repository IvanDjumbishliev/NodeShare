package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Chooses the eligible offer with the lowest hourly rate, breaking ties by the lowest offer identifier.
 */
public final class CheapestStrategy implements AllocationStrategy {

    private static final Comparator<OfferCandidate> CHEAPEST_FIRST = Comparator
            .comparing(
                    (OfferCandidate candidate) -> candidate.offer().hourlyRate(),
                    BigDecimal::compareTo)
            .thenComparing(candidate -> candidate.offer().id(), Long::compareTo);

    private final OfferEligibilityPolicy eligibilityPolicy;

    /**
     * Creates the strategy.
     *
     * @param eligibilityPolicy the policy deciding which candidates may be chosen
     * @throws DomainValidationException if the policy is {@code null}
     */
    public CheapestStrategy(OfferEligibilityPolicy eligibilityPolicy) {
        if (eligibilityPolicy == null) {
            throw new DomainValidationException("Eligibility policy must not be null");
        }
        this.eligibilityPolicy = eligibilityPolicy;
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.CHEAPEST;
    }

    @Override
    public Optional<OfferCandidate> select(List<OfferCandidate> candidates, AllocationRequest request) {
        return eligibilityPolicy.filterEligible(candidates, request).stream().min(CHEAPEST_FIRST);
    }
}
