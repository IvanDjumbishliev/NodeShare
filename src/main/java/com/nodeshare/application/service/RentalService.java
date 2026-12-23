package com.nodeshare.application.service;

import com.nodeshare.domain.allocation.OfferCandidate;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InsufficientCapacityException;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.repository.RentalRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RentalService {

    private final MarketplaceService marketplace;
    private final RentalTransactions transactions;
    private final RentalRepository rentals;

    public RentalService(MarketplaceService marketplace, RentalTransactions transactions, RentalRepository rentals) {
        this.marketplace = marketplace;
        this.transactions = transactions;
        this.rentals = rentals;
    }

    public Rental reserve(Long customerId, RentalRequest request) {
        requirePositiveId(customerId, "Customer id");
        if (request == null) {
            throw new DomainValidationException("Rental request is required");
        }
        Long offerId = request.offerId();
        if (offerId == null) {
            offerId = marketplace.recommend(request.allocation(), request.strategy())
                    .map(OfferCandidate::offer)
                    .orElseThrow(() -> new InsufficientCapacityException("No available offer matches the request"))
                    .id();
        }
        return transactions.reserve(customerId, offerId, request.allocation(), request.durationMinutes());
    }

    public List<Rental> history(Long customerId) {
        requirePositiveId(customerId, "Customer id");
        return rentals.findByCustomerId(customerId);
    }

    public Rental terminate(Long customerId, Long rentalId) {
        requirePositiveId(customerId, "Customer id");
        requirePositiveId(rentalId, "Rental id");
        return transactions.terminate(customerId, rentalId);
    }

    private static void requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new DomainValidationException(label + " must be positive");
        }
    }
}
