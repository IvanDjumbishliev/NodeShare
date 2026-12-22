package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import java.util.List;
import java.util.Optional;

/**
 * A way of choosing one offer among the candidates that can serve an allocation request.
 */
public interface AllocationStrategy {

    /**
     * Returns the type that identifies this strategy.
     *
     * @return the strategy type
     */
    AllocationStrategyType type();

    /**
     * Chooses the best eligible candidate for the request.
     *
     * @param candidates the candidates to choose from, left unmodified
     * @param request the request to serve
     * @return the chosen candidate, or empty when no candidate is eligible
     * @throws DomainValidationException if the list, the request or any list element is {@code null}
     */
    Optional<OfferCandidate> select(List<OfferCandidate> candidates, AllocationRequest request);
}
