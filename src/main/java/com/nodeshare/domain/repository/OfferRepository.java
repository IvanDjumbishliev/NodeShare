package com.nodeshare.domain.repository;

import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link Offer} aggregates.
 */
public interface OfferRepository {

    /**
     * Inserts or updates an offer.
     *
     * @param offer the offer to persist
     * @return the persisted offer, including its generated identifier
     */
    Offer save(Offer offer);

    /**
     * Finds an offer by identifier.
     *
     * @param id the offer identifier
     * @return the offer, or empty if none exists
     */
    Optional<Offer> findById(Long id);

    /**
     * Finds the identifier of the node that hosts an offer, without loading the offer itself.
     *
     * @param offerId the offer identifier
     * @return the node identifier, or empty if the offer does not exist
     */
    Optional<Long> findNodeIdByOfferId(Long offerId);

    /**
     * Finds all offers published on a node.
     *
     * @param nodeId the node identifier
     * @return the offers of the node, possibly empty
     */
    List<Offer> findByNodeId(Long nodeId);

    /**
     * Finds all offers published on nodes owned by a provider.
     *
     * @param ownerId the provider identifier
     * @return the offers of the provider, possibly empty
     */
    List<Offer> findByOwnerId(Long ownerId);

    /**
     * Finds enabled offers that match a customer's search criteria.
     *
     * @param serviceType the required service type
     * @param minResources the minimum resources the offer must be able to provide
     * @param maxHourlyRate the highest acceptable hourly rate
     * @return the matching offers, possibly empty
     */
    List<Offer> findAvailableOffers(ServiceType serviceType, ResourceVector minResources, BigDecimal maxHourlyRate);
}
