package com.nodeshare.application.service;

import com.nodeshare.application.port.ComputeProvider;
import com.nodeshare.domain.allocation.AllocationRequest;
import com.nodeshare.domain.exception.InsufficientCapacityException;
import com.nodeshare.domain.exception.ResourceNotFoundException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.Transaction;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.NodeRepository;
import com.nodeshare.domain.repository.OfferRepository;
import com.nodeshare.domain.repository.RentalRepository;
import com.nodeshare.domain.repository.TransactionRepository;
import com.nodeshare.domain.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class RentalTransactions {

    private static final Logger LOG = LoggerFactory.getLogger(RentalTransactions.class);

    private final NodeRepository nodes;
    private final UserRepository users;
    private final OfferRepository offers;
    private final RentalRepository rentals;
    private final TransactionRepository charges;
    private final BillingService billing;
    private final ComputeProvider compute;
    private final Clock clock;

    public RentalTransactions(
            NodeRepository nodes, UserRepository users, OfferRepository offers, RentalRepository rentals,
            TransactionRepository charges, BillingService billing, ComputeProvider compute, Clock clock) {
        this.nodes = nodes;
        this.users = users;
        this.offers = offers;
        this.rentals = rentals;
        this.charges = charges;
        this.billing = billing;
        this.compute = compute;
        this.clock = clock;
    }

    @Transactional
    public Rental reserve(Long customerId, Long offerId, AllocationRequest request, int durationMinutes) {
        Long nodeId = offers.findNodeIdByOfferId(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
        // Every operation affecting capacity takes the node lock before accessing other mutable rows.
        Node node = lockNode(nodeId);
        User customer = users.findByIdForUpdate(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        customer.requireCustomerCapability();
        Offer offer = offers.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
        requireAvailable(node, offer, request);

        Instant startsAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        BigDecimal charge = billing.chargeFor(offer.hourlyRate(), durationMinutes);
        customer.debit(charge);
        Rental rental = rentals.save(Rental.activate(customerId, offerId, request.requestedResources(),
                offer.hourlyRate(), charge, startsAt, startsAt.plus(durationMinutes, ChronoUnit.MINUTES)));
        users.save(customer);
        charges.save(Transaction.charge(rental.id(), charge, startsAt));

        InstanceRef instance = compute.provision(rental);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    releaseInstance(instance);
                }
            }
        });
        rental.assignInstanceRef(instance);
        return rentals.save(rental);
    }

    private void requireAvailable(Node node, Offer offer, AllocationRequest request) {
        BigDecimal maxRate = request.maxHourlyRate();
        if (!node.isOnline() || !offer.nodeId().equals(node.id()) || offer.serviceType() != request.serviceType()
                || !offer.acceptsRequest(request.requestedResources())
                || (maxRate != null && offer.hourlyRate().compareTo(maxRate) > 0)
                || !node.canAccommodate(request.requestedResources(), rentals.sumActiveAllocationsByNodeId(node.id()))) {
            throw new InsufficientCapacityException("The selected offer cannot fulfill the reservation");
        }
    }

    @Transactional
    public Rental terminate(Long customerId, Long rentalId) {
        return release(rentalId, rental -> {
            rental.requireOwnedBy(customerId);
            return rental.terminate(clock.instant().truncatedTo(ChronoUnit.MICROS));
        });
    }

    @Transactional
    public Rental expire(Long rentalId, Instant cutoff) {
        return release(rentalId, rental -> !rental.expiresAt().isAfter(cutoff) && rental.expire(cutoff));
    }

    private Rental release(Long rentalId, Predicate<Rental> transition) {
        Long nodeId = rentals.findNodeIdByRentalId(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found"));
        lockNode(nodeId);
        Rental rental = rentals.findByIdForUpdate(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found"));
        if (!transition.test(rental)) {
            return rental;
        }
        Rental released = rentals.save(rental);
        released.instanceRef().ifPresent(instance ->
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        releaseInstance(instance);
                    }
                }));
        return released;
    }

    private Node lockNode(Long nodeId) {
        return nodes.findByIdForUpdate(nodeId)
                .orElseThrow(() -> new ResourceNotFoundException("Node not found"));
    }

    private void releaseInstance(InstanceRef instance) {
        try {
            compute.release(instance);
        } catch (RuntimeException exception) {
            // Database completion cannot be changed by failures in the simulator.
            LOG.error("Could not release simulated instance {}", instance.value(), exception);
        }
    }
}
