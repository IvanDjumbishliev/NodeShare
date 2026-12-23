package com.nodeshare.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nodeshare.domain.exception.DuplicateResourceException;
import com.nodeshare.domain.exception.StaleResourceException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeMetric;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.RentalStatus;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import com.nodeshare.domain.model.Transaction;
import com.nodeshare.domain.model.TransactionType;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.NodeMetricRepository;
import com.nodeshare.domain.repository.NodeRepository;
import com.nodeshare.domain.repository.OfferRepository;
import com.nodeshare.domain.repository.RentalRepository;
import com.nodeshare.domain.repository.TransactionRepository;
import com.nodeshare.domain.repository.UserRepository;
import com.nodeshare.infrastructure.persistence.repository.JpaNodeRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Integration tests exercising all six JPA repository adapters against PostgreSQL 16.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class RepositoryAdaptersPostgresIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NodeRepository nodeRepository;

    @Autowired
    private OfferRepository offerRepository;

    @Autowired
    private RentalRepository rentalRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private NodeMetricRepository nodeMetricRepository;

    @Autowired
    private JpaNodeRepository jpaNodeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void cleanTables() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE transactions, node_metrics, rentals, offers, nodes, users "
                        + "RESTART IDENTITY CASCADE");
    }

    @Test
    void persistsUpdatesLocksUsersAndEnforcesUniqueEmail() {
        User saved = userRepository.save(User.register(
                "  Alice@Example.test ",
                "$2a$10$validBcryptHashPlaceholderValue1234567890",
                new BigDecimal("100.00")));

        assertThat(saved.id()).isNotNull();
        assertThat(saved.email()).isEqualTo("alice@example.test");
        assertThat(userRepository.existsByEmail("ALICE@EXAMPLE.TEST")).isTrue();
        assertThat(userRepository.findByEmail("alice@example.test")).isPresent();

        User updated = transactionTemplate.execute(status -> {
            User locked = userRepository.findByIdForUpdate(saved.id()).orElseThrow();
            locked.debit(new BigDecimal("27.50"));
            return userRepository.save(locked);
        });

        assertThat(updated).isNotNull();
        assertThat(updated.virtualBalance()).isEqualByComparingTo("72.50");
        assertThat(userRepository.findById(saved.id()).orElseThrow().virtualBalance())
                .isEqualByComparingTo("72.50");

        assertThrows(
                DuplicateResourceException.class,
                () -> userRepository.save(User.register("alice@example.test", "another-hash")));
    }

    @Test
    void persistsNodesIncrementsOptimisticVersionAndRejectsStaleUpdates() {
        User owner = userRepository.save(User.register("owner@nodeshare.test", "hash-owner"));
        Node initial = nodeRepository.save(
                Node.register(owner.id(), new ResourceVector(8, 16384, 500)));

        assertThat(initial.id()).isNotNull();
        assertThat(initial.version()).isZero();
        assertThat(nodeRepository.findByOwnerId(owner.id())).hasSize(1);
        assertThat(nodeRepository.findAllByIdIn(List.of(initial.id()))).hasSize(1);

        Node staleCopy = nodeRepository.findById(initial.id()).orElseThrow();

        Node updated = transactionTemplate.execute(status -> {
            Node locked = nodeRepository.findByIdForUpdate(initial.id()).orElseThrow();
            locked.updateCapacity(new ResourceVector(16, 32768, 1000), ResourceVector.ZERO);
            return nodeRepository.save(locked);
        });

        assertThat(updated).isNotNull();
        assertThat(updated.version()).isEqualTo(1L);
        assertThat(updated.capacity()).isEqualTo(new ResourceVector(16, 32768, 1000));

        staleCopy.changeStatus(NodeStatus.OFFLINE);
        assertThrows(
                StaleResourceException.class,
                () -> nodeRepository.save(staleCopy));
    }

    @Test
    void reloadsPreloadedUsersAndVersionedNodesWhenLocking() {
        User user = userRepository.save(User.register("refresh@nodeshare.test", "hash"));
        Node node = nodeRepository.save(Node.register(user.id(), new ResourceVector(8, 16384, 500)));
        TransactionTemplate concurrent = new TransactionTemplate(transactionTemplate.getTransactionManager());
        concurrent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(outer -> {
            assertThat(userRepository.findById(user.id()).orElseThrow().virtualBalance()).isEqualByComparingTo("0.00");
            assertThat(nodeRepository.findById(node.id()).orElseThrow().version()).isZero();

            concurrent.executeWithoutResult(inner -> {
                jdbcTemplate.update("UPDATE users SET virtual_balance = 37.00 WHERE id = ?", user.id());
                jdbcTemplate.update("UPDATE nodes SET cpu_units = 16, version = 1 WHERE id = ?", node.id());
            });

            User lockedUser = userRepository.findByIdForUpdate(user.id()).orElseThrow();
            Node lockedNode = nodeRepository.findByIdForUpdate(node.id()).orElseThrow();
            assertThat(lockedUser.virtualBalance()).isEqualByComparingTo("37.00");
            assertThat(lockedNode.version()).isEqualTo(1L);
            assertThat(lockedNode.capacity().cpu()).isEqualTo(16);
        });
    }

    @Test
    void lockingReadsRequireAnExistingTransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> userRepository.findByIdForUpdate(1L));
        assertThrows(IllegalTransactionStateException.class, () -> nodeRepository.findByIdForUpdate(1L));
        assertThrows(IllegalTransactionStateException.class, () -> rentalRepository.findByIdForUpdate(1L));
    }

    @Test
    void filtersAvailableOffersAndResolvesScalarNodeId() {
        User provider = userRepository.save(User.register("provider@nodeshare.test", "hash-p"));
        Node onlineNode = nodeRepository.save(
                Node.register(provider.id(), new ResourceVector(16, 32768, 1000), NodeStatus.ONLINE));
        Node offlineNode = nodeRepository.save(
                Node.register(provider.id(), new ResourceVector(16, 32768, 1000), NodeStatus.OFFLINE));

        Offer expensiveVps = offerRepository.save(Offer.publish(
                onlineNode.id(),
                ServiceType.VPS,
                new BigDecimal("1.5000"),
                new ResourceVector(8, 16384, 200)));
        Offer cheapVps = offerRepository.save(Offer.publish(
                onlineNode.id(),
                ServiceType.VPS,
                new BigDecimal("0.7500"),
                new ResourceVector(4, 8192, 100)));
        Offer storageOffer = offerRepository.save(Offer.publish(
                onlineNode.id(),
                ServiceType.STORAGE,
                new BigDecimal("0.2000"),
                new ResourceVector(0, 0, 500)));

        Offer disabledOffer = Offer.publish(
                onlineNode.id(),
                ServiceType.COMPUTE,
                new BigDecimal("0.3000"),
                new ResourceVector(4, 4096, 0));
        disabledOffer.disable();
        offerRepository.save(disabledOffer);

        offerRepository.save(Offer.publish(
                offlineNode.id(),
                ServiceType.VPS,
                new BigDecimal("0.1000"),
                new ResourceVector(8, 16384, 200)));

        assertThat(offerRepository.findNodeIdByOfferId(cheapVps.id())).contains(onlineNode.id());
        assertThat(offerRepository.findByNodeId(onlineNode.id())).hasSize(4);
        assertThat(offerRepository.findByOwnerId(provider.id())).hasSize(5);

        List<Offer> allAvailable = offerRepository.findAvailableOffers(null, null, null);
        assertThat(allAvailable)
                .extracting(Offer::id)
                .containsExactly(storageOffer.id(), cheapVps.id(), expensiveVps.id());

        List<Offer> filteredVps = offerRepository.findAvailableOffers(
                ServiceType.VPS,
                new ResourceVector(6, 8192, 100),
                new BigDecimal("2.0000"));
        assertThat(filteredVps).extracting(Offer::id).containsExactly(expensiveVps.id());

        List<Offer> rateCappedVps = offerRepository.findAvailableOffers(
                ServiceType.VPS,
                new ResourceVector(2, 4096, 50),
                new BigDecimal("1.0000"));
        assertThat(rateCappedVps).extracting(Offer::id).containsExactly(cheapVps.id());
    }

    @Test
    void tracksRentalLifecycleSumsActiveAllocationsAndFindsOverdueIds() {
        User provider = userRepository.save(User.register("host@nodeshare.test", "hash-h"));
        User customer = userRepository.save(User.register("renter@nodeshare.test", "hash-c"));
        Node nodeOne = nodeRepository.save(
                Node.register(provider.id(), new ResourceVector(16, 32768, 1000)));
        Node nodeTwo = nodeRepository.save(
                Node.register(provider.id(), new ResourceVector(8, 16384, 500)));

        Offer vpsOffer = offerRepository.save(Offer.publish(
                nodeOne.id(),
                ServiceType.VPS,
                new BigDecimal("1.0000"),
                new ResourceVector(8, 16384, 400)));
        Offer storageOffer = offerRepository.save(Offer.publish(
                nodeOne.id(),
                ServiceType.STORAGE,
                new BigDecimal("0.2500"),
                new ResourceVector(0, 0, 500)));
        Offer secondNodeOffer = offerRepository.save(Offer.publish(
                nodeTwo.id(),
                ServiceType.COMPUTE,
                new BigDecimal("0.5000"),
                new ResourceVector(4, 8192, 0)));

        Instant t0 = Instant.parse("2026-06-01T10:00:00Z");
        Rental activeVps = rentalRepository.save(Rental.activate(
                customer.id(),
                vpsOffer.id(),
                new ResourceVector(4, 8192, 100),
                new BigDecimal("1.0000"),
                new BigDecimal("2.00"),
                t0,
                t0.plusSeconds(7200)));
        Rental overdueStorage = rentalRepository.save(Rental.activate(
                customer.id(),
                storageOffer.id(),
                new ResourceVector(0, 0, 250),
                new BigDecimal("0.2500"),
                new BigDecimal("0.25"),
                t0,
                t0.plusSeconds(3600)));
        Rental terminatedRental = rentalRepository.save(Rental.activate(
                customer.id(),
                vpsOffer.id(),
                new ResourceVector(2, 4096, 50),
                new BigDecimal("1.0000"),
                new BigDecimal("1.00"),
                t0,
                t0.plusSeconds(3600)));

        transactionTemplate.executeWithoutResult(status -> {
            Rental lockedActive = rentalRepository.findByIdForUpdate(activeVps.id()).orElseThrow();
            lockedActive.assignInstanceRef(new InstanceRef("sim-" + lockedActive.id() + "-abc"));
            rentalRepository.save(lockedActive);

            Rental lockedTerminated = rentalRepository.findByIdForUpdate(terminatedRental.id()).orElseThrow();
            lockedTerminated.terminate(t0.plusSeconds(1800));
            rentalRepository.save(lockedTerminated);
        });

        Rental reloadedActive = rentalRepository.findById(activeVps.id()).orElseThrow();
        assertThat(reloadedActive.instanceRef()).contains(new InstanceRef("sim-" + activeVps.id() + "-abc"));
        assertThat(rentalRepository.findById(terminatedRental.id()).orElseThrow().status())
                .isEqualTo(RentalStatus.TERMINATED);

        assertThat(rentalRepository.findNodeIdByRentalId(activeVps.id())).contains(nodeOne.id());
        assertThat(rentalRepository.findByCustomerId(customer.id())).hasSize(3);
        assertThat(rentalRepository.findByNodeId(nodeOne.id())).hasSize(3);

        ResourceVector nodeOneAllocated = rentalRepository.sumActiveAllocationsByNodeId(nodeOne.id());
        assertThat(nodeOneAllocated).isEqualTo(new ResourceVector(4, 8192, 350));
        assertThat(rentalRepository.sumActiveAllocationsByNodeId(nodeTwo.id()))
                .isEqualTo(ResourceVector.ZERO);

        Rental activeOnNodeTwo = rentalRepository.save(Rental.activate(
                customer.id(),
                secondNodeOffer.id(),
                new ResourceVector(2, 4096, 0),
                new BigDecimal("0.5000"),
                new BigDecimal("1.00"),
                t0,
                t0.plusSeconds(10800)));
        assertThat(activeOnNodeTwo.id()).isNotNull();

        Map<Long, ResourceVector> batchSums = rentalRepository.sumActiveAllocationsByNodeIds(
                List.of(nodeOne.id(), nodeTwo.id()));
        assertThat(batchSums)
                .containsEntry(nodeOne.id(), new ResourceVector(4, 8192, 350))
                .containsEntry(nodeTwo.id(), new ResourceVector(2, 4096, 0));

        List<Long> overdueIds = rentalRepository.findOverdueActiveRentalIds(t0.plusSeconds(3600));
        assertThat(overdueIds).containsExactly(overdueStorage.id());
    }

    @Test
    void persistsTransactionsMetricsAndEnforcesOnDeleteRestrict() {
        User provider = userRepository.save(User.register("metrics-owner@nodeshare.test", "hash-m"));
        User customer = userRepository.save(User.register("payer@nodeshare.test", "hash-pay"));
        Node node = nodeRepository.save(
                Node.register(provider.id(), new ResourceVector(8, 16384, 250)));
        Offer offer = offerRepository.save(Offer.publish(
                node.id(),
                ServiceType.CONTAINER,
                new BigDecimal("0.5000"),
                new ResourceVector(4, 8192, 100)));

        Instant t0 = Instant.parse("2026-07-01T08:00:00Z");
        Rental rental = rentalRepository.save(Rental.activate(
                customer.id(),
                offer.id(),
                new ResourceVector(2, 2048, 20),
                new BigDecimal("0.5000"),
                new BigDecimal("1.50"),
                t0,
                t0.plusSeconds(10800)));

        Transaction savedTx = transactionRepository.save(
                Transaction.charge(rental.id(), new BigDecimal("1.50"), t0));
        assertThat(savedTx.id()).isNotNull();
        assertThat(transactionRepository.findById(savedTx.id())).isPresent();
        assertThat(transactionRepository.findByRentalIdAndType(rental.id(), TransactionType.CHARGE))
                .isPresent();
        assertThat(transactionRepository.findByRentalId(rental.id())).hasSize(1);
        assertThat(transactionRepository.findByCustomerId(customer.id())).hasSize(1);

        assertThrows(
                DuplicateResourceException.class,
                () -> transactionRepository.save(
                        Transaction.charge(rental.id(), new BigDecimal("1.50"), t0.plusSeconds(5))));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> transactionRepository.save(Transaction.charge(Long.MAX_VALUE, new BigDecimal("1.50"), t0)));

        nodeMetricRepository.save(NodeMetric.record(
                node.id(), t0, NodeStatus.ONLINE, new BigDecimal("18.50"), 2048));
        nodeMetricRepository.save(NodeMetric.record(
                node.id(), t0.plusSeconds(60), NodeStatus.ONLINE, new BigDecimal("42.75"), 4096));
        NodeMetric latest = nodeMetricRepository.save(NodeMetric.record(
                node.id(), t0.plusSeconds(120), NodeStatus.ONLINE, new BigDecimal("63.20"), 6144));

        assertThat(nodeMetricRepository.findLatestByNodeId(node.id()))
                .map(NodeMetric::id)
                .contains(latest.id());
        assertThat(nodeMetricRepository.findRecentByNodeId(node.id(), 2))
                .hasSize(2)
                .first()
                .extracting(NodeMetric::id)
                .isEqualTo(latest.id());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> transactionTemplate.executeWithoutResult(status -> {
                    jpaNodeRepository.deleteById(node.id());
                    jpaNodeRepository.flush();
                }));
    }
}
