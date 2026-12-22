package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;

/**
 * A persisted offer together with its node and the capacity the node still has free.
 *
 * @param offer the persisted offer under consideration
 * @param node the persisted node hosting the offer
 * @param nodeAvailableCapacity the capacity of the node that is not yet allocated to active rentals
 */
public record OfferCandidate(Offer offer, Node node, ResourceVector nodeAvailableCapacity) {

    /**
     * Validates the candidate.
     *
     * @throws DomainValidationException if a part is missing or not persisted, the offer is hosted on another node,
     *         or the available capacity exceeds the node capacity
     */
    public OfferCandidate {
        if (offer == null) {
            throw new DomainValidationException("Offer candidate offer must not be null");
        }
        if (node == null) {
            throw new DomainValidationException("Offer candidate node must not be null");
        }
        if (nodeAvailableCapacity == null) {
            throw new DomainValidationException("Offer candidate available capacity must not be null");
        }
        if (offer.id() == null) {
            throw new DomainValidationException("Offer candidate offer must be persisted");
        }
        if (node.id() == null) {
            throw new DomainValidationException("Offer candidate node must be persisted");
        }
        if (!offer.nodeId().equals(node.id())) {
            throw new DomainValidationException(
                    "Offer " + offer.id() + " is hosted on node " + offer.nodeId() + ", not on node " + node.id());
        }
        if (!nodeAvailableCapacity.fitsWithin(node.capacity())) {
            throw new DomainValidationException(
                    "Available capacity " + nodeAvailableCapacity + " exceeds node capacity " + node.capacity());
        }
    }
}
