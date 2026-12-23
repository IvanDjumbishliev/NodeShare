package com.nodeshare.infrastructure.compute;

import com.nodeshare.application.port.ComputeProvider;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InvalidRentalStateException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Rental;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * In-memory simulated {@link ComputeProvider} generating unique {@code sim-<rentalId>-<uuid>} references.
 */
@Component
public class SimulatedComputeProvider implements ComputeProvider {

    private static final String INSTANCE_PREFIX = "sim-";

    private final Map<Long, InstanceRef> activeByRentalId = new HashMap<>();

    public SimulatedComputeProvider() {
    }

    @Override
    public synchronized InstanceRef provision(Rental rental) {
        if (rental == null) {
            throw new DomainValidationException("Rental must not be null");
        }
        if (rental.id() == null || rental.id() <= 0) {
            throw new DomainValidationException("Cannot provision instance for an unpersisted rental");
        }
        if (!rental.isActive()) {
            throw new InvalidRentalStateException("Cannot provision instance for a non-active rental");
        }

        InstanceRef trackedRef = activeByRentalId.get(rental.id());
        Optional<InstanceRef> assignedRef = rental.instanceRef();
        if (assignedRef.isPresent()) {
            InstanceRef existingRef = assignedRef.get();
            if (trackedRef == null) {
                activeByRentalId.put(rental.id(), existingRef);
                return existingRef;
            }
            if (!trackedRef.equals(existingRef)) {
                throw new InvalidRentalStateException(
                        "Rental " + rental.id() + " is already provisioned with a different instance reference");
            }
            return trackedRef;
        }

        return activeByRentalId.computeIfAbsent(
                rental.id(), id -> new InstanceRef(INSTANCE_PREFIX + id + "-" + UUID.randomUUID()));
    }

    @Override
    public synchronized void release(InstanceRef instanceRef) {
        if (instanceRef == null) {
            throw new DomainValidationException("Instance reference must not be null");
        }
        activeByRentalId.values().remove(instanceRef);
    }

    /**
     * Tells whether the given simulated instance is currently tracked as active in memory.
     *
     * @param instanceRef the instance reference to inspect
     * @return {@code true} if currently tracked as active
     */
    public synchronized boolean isProvisioned(InstanceRef instanceRef) {
        return instanceRef != null && activeByRentalId.containsValue(instanceRef);
    }
}
