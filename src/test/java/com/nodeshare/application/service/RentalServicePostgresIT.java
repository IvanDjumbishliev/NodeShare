package com.nodeshare.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nodeshare.domain.allocation.AllocationRequest;
import com.nodeshare.domain.allocation.AllocationStrategyType;
import com.nodeshare.domain.exception.InsufficientBalanceException;
import com.nodeshare.domain.exception.InsufficientCapacityException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.RentalStatus;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.NodeRepository;
import com.nodeshare.domain.repository.OfferRepository;
import com.nodeshare.domain.repository.RentalRepository;
import com.nodeshare.domain.repository.TransactionRepository;
import com.nodeshare.domain.repository.UserRepository;
import com.nodeshare.infrastructure.compute.SimulatedComputeProvider;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class RentalServicePostgresIT {

    private static final Instant NOW = Instant.parse("2026-07-14T10:00:00Z");
    private static final ResourceVector CAPACITY = new ResourceVector(2, 1024, 10);
    private static final BigDecimal CREDIT = new BigDecimal("100.00");
    private static final AllocationRequest ALLOCATION = new AllocationRequest(ServiceType.CONTAINER, CAPACITY, null);

    @Container
    static final PostgreSQLContainer<?> DATABASE = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private RentalService service;
    @Autowired private MarketplaceService marketplace;
    @Autowired private RentalTransactions transactions;
    @Autowired private RentalRepository rentals;
    @Autowired private UserRepository users;
    @Autowired private NodeRepository nodes;
    @Autowired private OfferRepository offers;
    @Autowired private TransactionRepository charges;
    @Autowired private SimulatedComputeProvider compute;
    @Autowired private TransactionTemplate transactionTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", DATABASE::getJdbcUrl);
        registry.add("spring.datasource.username", DATABASE::getUsername);
        registry.add("spring.datasource.password", DATABASE::getPassword);
    }

    @Test
    void overlappingRequestsForDifferentOffersOnTheSameNodeCannotBothDebit() throws Exception {
        User first = user("race-first", CREDIT);
        User second = user("race-second", CREDIT);
        Node node = nodes.save(Node.register(first.id(), CAPACITY));
        Offer firstOffer = offer(node);
        Offer secondOffer = offer(node);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> tryReserveTogether(first, firstOffer, ready, start));
            var b = executor.submit(() -> tryReserveTogether(second, secondOffer, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(a.get(10, TimeUnit.SECONDS)).isNotEqualTo(b.get(10, TimeUnit.SECONDS));
        }

        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(CAPACITY);
        assertThat(marketplace.browse(ServiceType.CONTAINER, CAPACITY, null))
                .noneMatch(candidate -> candidate.node().id().equals(node.id()));
        assertThat(balance(first).add(balance(second))).isEqualByComparingTo("198.75");
        assertThat(charges.findByCustomerId(first.id()).size() + charges.findByCustomerId(second.id()).size())
                .isEqualTo(1);
    }

    @Test
    void concurrentPartialOfferUpdatesPreserveBothChanges() throws Exception {
        User provider = user("patch-owner", CREDIT);
        Node node = nodes.save(Node.register(provider.id(), CAPACITY));
        Offer offer = offer(node);
        var started = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = transactionTemplate.execute(status -> {
                marketplace.updateOffer(provider.id(), offer.id(), new BigDecimal("3.0000"),
                        null, null, null, null);
                var update = executor.submit(() -> {
                    started.countDown();
                    return marketplace.updateOffer(provider.id(), offer.id(), null, null, null, null, false);
                });
                try {
                    assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
                return update;
            });
            assertThat(pending.get(10, TimeUnit.SECONDS).hourlyRate()).isEqualByComparingTo("3.0000");
        }

        Offer updated = offers.findById(offer.id()).orElseThrow();
        assertThat(updated.hourlyRate()).isEqualByComparingTo("3.0000");
        assertThat(updated.isEnabled()).isFalse();
    }

    @Test
    void insufficientFundsLeaveNoRentalChargeOrAllocation() {
        User provider = user("funds-provider", CREDIT);
        User customer = user("funds-customer", BigDecimal.ZERO);
        Node node = nodes.save(Node.register(provider.id(), CAPACITY));
        Offer offer = offer(node);

        assertThatThrownBy(() -> service.reserve(customer.id(), request(offer)))
                .isInstanceOf(InsufficientBalanceException.class);
        assertThat(service.history(customer.id())).isEmpty();
        assertThat(charges.findByCustomerId(customer.id())).isEmpty();
        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(ResourceVector.ZERO);
        assertThat(balance(customer)).isEqualByComparingTo("0.00");
    }

    @Test
    void rollbackAfterProvisionRestoresBalanceAndReleasesSimulatorInstance() {
        User customer = user("rollback", CREDIT);
        Node node = nodes.save(Node.register(customer.id(), CAPACITY));
        Offer offer = offer(node);

        InstanceRef instance = transactionTemplate.execute(status -> {
            Rental rental = service.reserve(customer.id(), request(offer));
            status.setRollbackOnly();
            return rental.instanceRef().orElseThrow();
        });

        assertThat(compute.isProvisioned(instance)).isFalse();
        assertThat(rentals.findByNodeId(node.id())).isEmpty();
        assertThat(charges.findByCustomerId(customer.id())).isEmpty();
        assertThat(balance(customer)).isEqualByComparingTo(CREDIT);
    }

    @Test
    void ownerTerminationIsIdempotentAndExpiryReleasesAtTheBoundary() {
        User customer = user("release-owner", CREDIT);
        User other = user("release-other", CREDIT);
        Node node = nodes.save(Node.register(customer.id(), CAPACITY));
        Offer offer = offer(node);
        Rental rental = service.reserve(customer.id(), request(offer));
        InstanceRef instance = rental.instanceRef().orElseThrow();

        assertThatThrownBy(() -> service.terminate(other.id(), rental.id()))
                .isInstanceOf(UnauthorizedOperationException.class);
        transactionTemplate.executeWithoutResult(status -> {
            service.terminate(customer.id(), rental.id());
            status.setRollbackOnly();
        });
        assertThat(compute.isProvisioned(instance)).isTrue();
        assertThat(rentals.findById(rental.id()).orElseThrow().status()).isEqualTo(RentalStatus.ACTIVE);

        Rental terminated = service.terminate(customer.id(), rental.id());
        assertThat(terminated.status()).isEqualTo(RentalStatus.TERMINATED);
        assertThat(service.terminate(customer.id(), rental.id()).releasedAt()).isEqualTo(terminated.releasedAt());
        assertThat(compute.isProvisioned(instance)).isFalse();

        RentalRequest automatic = new RentalRequest(null, AllocationStrategyType.CHEAPEST, ALLOCATION, 30);
        Rental second = service.reserve(customer.id(), automatic);
        assertThat(transactions.expire(second.id(), second.expiresAt().minusSeconds(1)).isActive()).isTrue();
        Rental expired = transactions.expire(second.id(), second.expiresAt());
        assertThat(expired.status()).isEqualTo(RentalStatus.EXPIRED);
        assertThat(transactions.expire(second.id(), second.expiresAt().plusSeconds(10)).releasedAt())
                .isEqualTo(expired.releasedAt());
        assertThat(compute.isProvisioned(second.instanceRef().orElseThrow())).isFalse();
        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(ResourceVector.ZERO);
        assertThat(charges.findByCustomerId(customer.id())).hasSize(2);
        assertThat(balance(customer)).isEqualByComparingTo("97.50");
    }

    private boolean tryReserveTogether(User user, Offer offer, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Reservation threads did not start together");
        }
        try {
            service.reserve(user.id(), request(offer));
            return true;
        } catch (InsufficientCapacityException expected) {
            assertThat(service.history(user.id())).isEmpty();
            return false;
        }
    }

    private User user(String name, BigDecimal balance) {
        return users.save(User.register(name + "@nodeshare.test", "unused-hash", balance));
    }

    private Offer offer(Node node) {
        return offers.save(Offer.publish(node.id(), ServiceType.CONTAINER, new BigDecimal("2.50"), CAPACITY));
    }

    private RentalRequest request(Offer offer) {
        return new RentalRequest(offer.id(), null, ALLOCATION, 30);
    }

    private BigDecimal balance(User user) {
        return users.findById(user.id()).orElseThrow().virtualBalance();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedTime {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
