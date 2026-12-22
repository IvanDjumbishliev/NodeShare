package com.nodeshare.domain.allocation;

/**
 * The supported ways of choosing one offer among several eligible candidates.
 */
public enum AllocationStrategyType {

    /** Picks the offer with the lowest hourly rate. */
    CHEAPEST,

    /** Picks the offer that leaves the least unused capacity on its node, relative to the request. */
    BEST_FIT
}
