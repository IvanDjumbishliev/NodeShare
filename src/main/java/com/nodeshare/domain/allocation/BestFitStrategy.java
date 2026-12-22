package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.ResourceVector;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Chooses the eligible offer whose node would be left with the least unused capacity relative to the request.
 *
 * <p>The score of a candidate is the mean, over every resource dimension the request asks for, of the node's free
 * capacity in excess of the request divided by the requested amount. A score of zero is an exact fit; lower is
 * tighter. Ties are broken by the lowest hourly rate and then by the lowest offer identifier.
 */
public final class BestFitStrategy implements AllocationStrategy {

    /** Number of decimal places of a fit score. */
    public static final int SCORE_SCALE = 8;

    /** Rounding applied to every division when computing a fit score. */
    public static final RoundingMode SCORE_ROUNDING = RoundingMode.HALF_UP;

    private static final Comparator<ScoredCandidate> TIGHTEST_FIT_FIRST = Comparator
            .comparing(ScoredCandidate::score, BigDecimal::compareTo)
            .thenComparing(scored -> scored.candidate().offer().hourlyRate(), BigDecimal::compareTo)
            .thenComparing(scored -> scored.candidate().offer().id(), Long::compareTo);

    private final OfferEligibilityPolicy eligibilityPolicy;

    /**
     * Creates the strategy.
     *
     * @param eligibilityPolicy the policy deciding which candidates may be chosen
     * @throws DomainValidationException if the policy is {@code null}
     */
    public BestFitStrategy(OfferEligibilityPolicy eligibilityPolicy) {
        if (eligibilityPolicy == null) {
            throw new DomainValidationException("Eligibility policy must not be null");
        }
        this.eligibilityPolicy = eligibilityPolicy;
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.BEST_FIT;
    }

    @Override
    public Optional<OfferCandidate> select(List<OfferCandidate> candidates, AllocationRequest request) {
        return eligibilityPolicy.filterEligible(candidates, request).stream()
                .map(candidate -> new ScoredCandidate(candidate, score(candidate, request.requestedResources())))
                .min(TIGHTEST_FIT_FIRST)
                .map(ScoredCandidate::candidate);
    }

    private static BigDecimal score(OfferCandidate candidate, ResourceVector requested) {
        ResourceVector available = candidate.nodeAvailableCapacity();
        BigDecimal sumOfTerms = BigDecimal.ZERO;
        int activeDimensionCount = 0;
        if (requested.cpu() > 0) {
            sumOfTerms = sumOfTerms.add(relativeSlack(available.cpu(), requested.cpu()));
            activeDimensionCount++;
        }
        if (requested.ramMb() > 0) {
            sumOfTerms = sumOfTerms.add(relativeSlack(available.ramMb(), requested.ramMb()));
            activeDimensionCount++;
        }
        if (requested.diskGb() > 0) {
            sumOfTerms = sumOfTerms.add(relativeSlack(available.diskGb(), requested.diskGb()));
            activeDimensionCount++;
        }
        return sumOfTerms.divide(BigDecimal.valueOf(activeDimensionCount), SCORE_SCALE, SCORE_ROUNDING);
    }

    private static BigDecimal relativeSlack(int availableAmount, int requestedAmount) {
        return BigDecimal.valueOf((long) availableAmount - (long) requestedAmount)
                .divide(BigDecimal.valueOf(requestedAmount), SCORE_SCALE, SCORE_ROUNDING);
    }

    private record ScoredCandidate(OfferCandidate candidate, BigDecimal score) {
    }
}
