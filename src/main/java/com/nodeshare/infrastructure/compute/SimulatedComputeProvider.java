package com.nodeshare.infrastructure.compute;

import com.nodeshare.application.port.ComputeProvider;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InvalidRentalStateException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Rental;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * In-memory simulated {@link ComputeProvider} generating deterministic {@code sim-<rentalId>-<uuid>} references.
 */
@Component
public class SimulatedComputeProvider implements ComputeProvider {

    private static final String INSTANCE_PREFIX = "sim-";

    private final Set<InstanceRef> activeInstances = ConcurrentHashMap.newKeySet();

    public SimulatedComputeProvider() {
    }

    @Override
    public InstanceRef provision(Rental rental) {
        if (rental == null) {
            throw new DomainValidationException("Rental must not be null");
        }
        if (rental.id() == null || rental.id() <= 0) {
            throw new DomainValidationException("Cannot provision instance for an unpersisted rental");
        }
        if (!rental.isActive()) {
            throw new InvalidRentalStateException("Cannot provision instance for a non-active rental");
        }
        InstanceRef instanceRef = new InstanceRef(INSTANCE_PREFIX + rental.id() + "-" + UUID.randomUUID());
        activeInstances.add(instanceRef);
        return instanceRef;
    }

    @Override
    public void release(InstanceRef instanceRef) {
        if (instanceRef == null) {
            throw new DomainValidationException("Instance reference must not be null");
        }
        activeInstances.remove(instanceRef);
    }

    /**
     * Tells whether the given simulated instance is currently tracked as active in memory.
     *
     * @param instanceRef the instance reference to inspect
     * @return {@code true} if currently tracked as active
     */
    public boolean isProvisioned(InstanceRef instanceRef) {
        return instanceRef != null && activeInstances.contains(instanceRef);
    }
}
