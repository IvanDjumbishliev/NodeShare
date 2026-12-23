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
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link SimulatedComputeProvider}.
 */
class SimulatedComputeProviderTest {

    private final SimulatedComputeProvider provider = new SimulatedComputeProvider();

    @Test
    void provisionsUniqueSimulatedInstanceAndReleasesIdempotently() {
        Instant startsAt = Instant.parse("2026-06-01T12:00:00Z");
        Rental rental = Rental.reconstitute(
                42L,
                10L,
                20L,
                new ResourceVector(2, 4096, 50),
                RentalStatus.ACTIVE,
                new BigDecimal("0.7500"),
                new BigDecimal("1.50"),
                startsAt,
                startsAt.plusSeconds(7200),
                null,
                null);

        InstanceRef first = provider.provision(rental);
        InstanceRef second = provider.provision(rental);

        assertThat(first.value()).startsWith("sim-42-");
        assertThat(second.value()).startsWith("sim-42-");
        assertThat(first).isNotEqualTo(second);
        assertThat(provider.isProvisioned(first)).isTrue();

        provider.release(first);
        assertThat(provider.isProvisioned(first)).isFalse();

        provider.release(first);
        provider.release(new InstanceRef("sim-999-unknown"));
        assertThat(provider.isProvisioned(second)).isTrue();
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
