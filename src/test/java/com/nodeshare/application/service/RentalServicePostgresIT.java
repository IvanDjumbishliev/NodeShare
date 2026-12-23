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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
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

    @Test
    void manyConcurrentReservationsOnMultiSlotNodeNeverExceedCapacity() throws Exception {
        User provider = user("multi-slot-provider", CREDIT);
        ResourceVector threeSlots = new ResourceVector(6, 3072, 30);
        Node node = nodes.save(Node.register(provider.id(), threeSlots));
        Offer multiSlotOffer = offer(node);
        List<User> customers = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            customers.add(user("multi-slot-customer-" + i, CREDIT));
        }

        var ready = new CountDownLatch(customers.size());
        var start = new CountDownLatch(1);
        List<Boolean> outcomes = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(customers.size())) {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (User customer : customers) {
                futures.add(executor.submit(() -> tryReserveTogether(customer, multiSlotOffer, ready, start)));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<Boolean> future : futures) {
                outcomes.add(future.get(15, TimeUnit.SECONDS));
            }
        }

        assertThat(outcomes.stream().filter(Boolean::booleanValue).count()).isEqualTo(3L);
        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(threeSlots);

        List<Rental> nodeRentals = rentals.findByNodeId(node.id());
        assertThat(nodeRentals).hasSize(3).allMatch(Rental::isActive);
        Set<InstanceRef> instances = nodeRentals.stream()
                .map(rental -> rental.instanceRef().orElseThrow())
                .collect(Collectors.toSet());
        assertThat(instances).hasSize(3).allMatch(compute::isProvisioned);

        int totalCharges = customers.stream()
                .mapToInt(customer -> charges.findByCustomerId(customer.id()).size())
                .sum();
        BigDecimal remainingTotal = customers.stream()
                .map(this::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalCharges).isEqualTo(3);
        assertThat(remainingTotal).isEqualByComparingTo("796.25");
    }

    @Test
    void concurrentDuplicateTerminationsReleaseCapacityAndSimulatorInstanceExactlyOnce() throws Exception {
        User customer = user("dup-term-owner", CREDIT);
        Node node = nodes.save(Node.register(customer.id(), CAPACITY));
        Offer singleOffer = offer(node);
        Rental active = service.reserve(customer.id(), request(singleOffer));
        InstanceRef instance = active.instanceRef().orElseThrow();

        int threadCount = 6;
        var ready = new CountDownLatch(threadCount);
        var start = new CountDownLatch(1);
        List<Rental> results = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(threadCount)) {
            List<Future<Rental>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Termination threads did not start together");
                    }
                    return service.terminate(customer.id(), active.id());
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<Rental> future : futures) {
                results.add(future.get(15, TimeUnit.SECONDS));
            }
        }

        assertThat(results).hasSize(threadCount)
                .allMatch(rental -> rental.status() == RentalStatus.TERMINATED);
        Set<Instant> releaseTimestamps = results.stream()
                .map(rental -> rental.releasedAt().orElseThrow())
                .collect(Collectors.toSet());
        assertThat(releaseTimestamps).hasSize(1);
        assertThat(compute.isProvisioned(instance)).isFalse();
        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(ResourceVector.ZERO);
        assertThat(charges.findByCustomerId(customer.id())).hasSize(1);
        assertThat(balance(customer)).isEqualByComparingTo("98.75");
    }

    @Test
    void expirySchedulerSweepsOverdueActiveRentalsAndFreesNodeCapacity() {
        User customer = user("scheduler-owner", CREDIT);
        Node node = nodes.save(Node.register(customer.id(), CAPACITY));
        Offer scheduledOffer = offer(node);
        Rental active = service.reserve(customer.id(), request(scheduledOffer));
        InstanceRef instance = active.instanceRef().orElseThrow();

        Clock oneSecondBeforeExpiry = Clock.fixed(active.expiresAt().minusSeconds(1), ZoneOffset.UTC);
        new RentalExpiryScheduler(rentals, transactions, oneSecondBeforeExpiry).expireDueRentals();
        assertThat(rentals.findById(active.id()).orElseThrow().status()).isEqualTo(RentalStatus.ACTIVE);
        assertThat(compute.isProvisioned(instance)).isTrue();
        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(CAPACITY);

        Clock atExpiry = Clock.fixed(active.expiresAt(), ZoneOffset.UTC);
        new RentalExpiryScheduler(rentals, transactions, atExpiry).expireDueRentals();
        Rental expired = rentals.findById(active.id()).orElseThrow();
        assertThat(expired.status()).isEqualTo(RentalStatus.EXPIRED);
        assertThat(expired.releasedAt()).contains(active.expiresAt());
        assertThat(compute.isProvisioned(instance)).isFalse();
        assertThat(rentals.sumActiveAllocationsByNodeId(node.id())).isEqualTo(ResourceVector.ZERO);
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
