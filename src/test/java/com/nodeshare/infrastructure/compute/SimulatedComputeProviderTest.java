package com.nodeshare.infrastructure.compute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InvalidRentalStateException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.RentalStatus;
import com.nodeshare.domain.model.ResourceVector;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link SimulatedComputeProvider}.
 */
class SimulatedComputeProviderTest {

    private final SimulatedComputeProvider provider = new SimulatedComputeProvider();

    @Test
    void provisionsUniqueSimulatedInstancesPerRentalAndReleasesIdempotently() {
        Rental firstRental = activeRental(42L, null);
        Rental secondRental = activeRental(44L, null);

        InstanceRef first = provider.provision(firstRental);
        InstanceRef second = provider.provision(secondRental);

        assertThat(first.value()).startsWith("sim-42-");
        assertThat(second.value()).startsWith("sim-44-");
        assertThat(first).isNotEqualTo(second);
        assertThat(provider.isProvisioned(first)).isTrue();
        assertThat(provider.isProvisioned(second)).isTrue();

        provider.release(first);
        assertThat(provider.isProvisioned(first)).isFalse();

        provider.release(first);
        provider.release(new InstanceRef("sim-999-unknown"));
        assertThat(provider.isProvisioned(second)).isTrue();
    }

    @Test
    void returnsExistingAssignedInstanceRefWithoutAllocatingAnother() {
        InstanceRef existingRef = new InstanceRef("sim-42-existing");
        Rental rentalWithAssignedRef = activeRental(42L, existingRef);

        SimulatedComputeProvider restartedProvider = new SimulatedComputeProvider();
        InstanceRef provisioned = restartedProvider.provision(rentalWithAssignedRef);

        assertThat(provisioned).isEqualTo(existingRef);
        assertThat(restartedProvider.isProvisioned(existingRef)).isTrue();

        restartedProvider.release(existingRef);
        assertThat(restartedProvider.isProvisioned(existingRef)).isFalse();
        restartedProvider.release(existingRef);
    }

    @Test
    void returnsConsistentReferenceForRepeatedAndConcurrentUnassignedProvisioning() throws Exception {
        Rental rental = activeRental(55L, null);

        InstanceRef first = provider.provision(rental);
        InstanceRef retry = provider.provision(rental);
        assertThat(retry).isEqualTo(first);

        int threads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Callable<InstanceRef>> tasks = new ArrayList<>();
            Rental concurrentRental = activeRental(56L, null);
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return provider.provision(concurrentRental);
                });
            }
            List<Future<InstanceRef>> futures = new ArrayList<>();
            for (Callable<InstanceRef> task : tasks) {
                futures.add(executor.submit(task));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            Set<InstanceRef> results = new HashSet<>();
            for (Future<InstanceRef> future : futures) {
                results.add(future.get(5, TimeUnit.SECONDS));
            }
            assertThat(results).hasSize(1);
            InstanceRef concurrentRef = results.iterator().next();
            assertThat(concurrentRef.value()).startsWith("sim-56-");
            assertThat(provider.isProvisioned(concurrentRef)).isTrue();

            provider.release(concurrentRef);
            assertThat(provider.isProvisioned(concurrentRef)).isFalse();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void allowsReprovisioningAfterReleaseForUnassignedRental() {
        Rental rental = activeRental(77L, null);

        InstanceRef first = provider.provision(rental);
        assertThat(provider.isProvisioned(first)).isTrue();

        provider.release(first);
        assertThat(provider.isProvisioned(first)).isFalse();

        InstanceRef reprovisioned = provider.provision(rental);
        assertThat(reprovisioned).isNotEqualTo(first);
        assertThat(provider.isProvisioned(reprovisioned)).isTrue();
        assertThat(provider.isProvisioned(first)).isFalse();
    }

    @Test
    void rejectsConflictingAssignedInstanceRefWithoutMutatingTrackedRegistry() {
        InstanceRef trackedRef = provider.provision(activeRental(88L, null));
        InstanceRef conflictingRef = new InstanceRef("sim-88-conflicting");
        Rental conflictingRental = activeRental(88L, conflictingRef);

        assertThrows(InvalidRentalStateException.class, () -> provider.provision(conflictingRental));

        assertThat(provider.isProvisioned(trackedRef)).isTrue();
        assertThat(provider.isProvisioned(conflictingRef)).isFalse();
        assertThat(provider.provision(activeRental(88L, trackedRef))).isEqualTo(trackedRef);
    }

    private static Rental activeRental(Long id, InstanceRef instanceRef) {
        Instant startsAt = Instant.parse("2026-06-01T12:00:00Z");
        return Rental.reconstitute(
                id,
                10L,
                20L,
                new ResourceVector(2, 4096, 50),
                RentalStatus.ACTIVE,
                new BigDecimal("0.7500"),
                new BigDecimal("1.50"),
                startsAt,
                startsAt.plusSeconds(7200),
                instanceRef,
                null);
    }

    @Test
    void rejectsNullUnpersistedOrReleasedRentalsAndNullReleaseRef() {
        Instant startsAt = Instant.parse("2026-06-01T12:00:00Z");
        Rental unpersisted = Rental.activate(
                10L,
                20L,
                new ResourceVector(2, 4096, 50),
                new BigDecimal("0.7500"),
                new BigDecimal("1.50"),
                startsAt,
                startsAt.plusSeconds(3600));
        Rental terminated = Rental.reconstitute(
                43L,
                10L,
                20L,
                new ResourceVector(2, 4096, 50),
                RentalStatus.TERMINATED,
                new BigDecimal("0.7500"),
                new BigDecimal("1.50"),
                startsAt,
                startsAt.plusSeconds(3600),
                null,
                startsAt.plusSeconds(600));

        assertThrows(DomainValidationException.class, () -> provider.provision(null));
        assertThrows(DomainValidationException.class, () -> provider.provision(unpersisted));
        assertThrows(InvalidRentalStateException.class, () -> provider.provision(terminated));
        assertThrows(DomainValidationException.class, () -> provider.release(null));
    }
}
