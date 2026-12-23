package com.nodeshare.infrastructure.persistence.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nodeshare.domain.exception.DomainValidationException;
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
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.NodeMetricEntity;
import com.nodeshare.infrastructure.persistence.entity.OfferEntity;
import com.nodeshare.infrastructure.persistence.entity.RentalEntity;
import com.nodeshare.infrastructure.persistence.entity.TransactionEntity;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PersistenceMappersTest {

    private final UserEntityMapper userMapper = new UserEntityMapper();
    private final NodeEntityMapper nodeMapper = new NodeEntityMapper();
    private final OfferEntityMapper offerMapper = new OfferEntityMapper();
    private final RentalEntityMapper rentalMapper = new RentalEntityMapper();
    private final TransactionEntityMapper transactionMapper = new TransactionEntityMapper();
    private final NodeMetricEntityMapper metricMapper = new NodeMetricEntityMapper();

    @Test
    void userMapperRoundTripsAllFieldsAndRejectsNull() {
        User domain = User.reconstitute(
                7L, "alice@example.test", "$2a$10$hashed", new BigDecimal("42.50"), true, false);
        UserEntity entity = userMapper.toEntity(domain);
        User roundTripped = userMapper.toDomain(entity);

        assertThat(roundTripped.id()).isEqualTo(7L);
        assertThat(roundTripped.email()).isEqualTo("alice@example.test");
        assertThat(roundTripped.passwordHash()).isEqualTo("$2a$10$hashed");
        assertThat(roundTripped.virtualBalance()).isEqualByComparingTo("42.50");
        assertThat(roundTripped.isProvider()).isTrue();
        assertThat(roundTripped.isCustomer()).isFalse();
        assertThatThrownBy(() -> userMapper.toEntity(null)).isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> userMapper.toDomain(null)).isInstanceOf(DomainValidationException.class);
    }

    @Test
    void nodeMapperRoundTripsCapacityStatusAndVersion() {
        UserEntity ownerRef = new UserEntity();
        ownerRef.setId(11L);

        Node domain = Node.reconstitute(
                3L, 11L, new ResourceVector(8, 16384, 500), NodeStatus.ONLINE, 4L);
        NodeEntity entity = nodeMapper.toEntity(domain, ownerRef);
        Node roundTripped = nodeMapper.toDomain(entity);

        assertThat(roundTripped.id()).isEqualTo(3L);
        assertThat(roundTripped.ownerId()).isEqualTo(11L);
        assertThat(roundTripped.capacity()).isEqualTo(new ResourceVector(8, 16384, 500));
        assertThat(roundTripped.status()).isEqualTo(NodeStatus.ONLINE);
        assertThat(roundTripped.version()).isEqualTo(4L);
        assertThatThrownBy(() -> nodeMapper.toEntity(domain, null)).isInstanceOf(DomainValidationException.class);
    }

    @Test
    void offerMapperRoundTripsRateResourcesAndEnabledFlag() {
        NodeEntity nodeRef = new NodeEntity();
        nodeRef.setId(3L);

        Offer domain = Offer.reconstitute(
                9L, 3L, ServiceType.CONTAINER, new BigDecimal("1.2500"), new ResourceVector(2, 4096, 50), false);
        OfferEntity entity = offerMapper.toEntity(domain, nodeRef);
        Offer roundTripped = offerMapper.toDomain(entity);

        assertThat(roundTripped.id()).isEqualTo(9L);
        assertThat(roundTripped.nodeId()).isEqualTo(3L);
        assertThat(roundTripped.serviceType()).isEqualTo(ServiceType.CONTAINER);
        assertThat(roundTripped.hourlyRate()).isEqualByComparingTo("1.2500");
        assertThat(roundTripped.maxResources()).isEqualTo(new ResourceVector(2, 4096, 50));
        assertThat(roundTripped.isEnabled()).isFalse();
    }

    @Test
    void rentalMapperRoundTripsActiveAndTerminatedStatesWithNullableFields() {
        UserEntity customerRef = new UserEntity();
        customerRef.setId(12L);
        OfferEntity offerRef = new OfferEntity();
        offerRef.setId(9L);

        Instant startsAt = Instant.parse("2026-12-23T10:00:00Z");
        Instant expiresAt = Instant.parse("2026-12-23T12:00:00Z");
        Rental active = Rental.reconstitute(
                21L, 12L, 9L, new ResourceVector(2, 2048, 20), RentalStatus.ACTIVE,
                new BigDecimal("1.5000"), new BigDecimal("3.00"), startsAt, expiresAt, null, null);
        RentalEntity activeEntity = rentalMapper.toEntity(active, customerRef, offerRef);
        Rental roundTrippedActive = rentalMapper.toDomain(activeEntity);

        assertThat(roundTrippedActive.status()).isEqualTo(RentalStatus.ACTIVE);
        assertThat(roundTrippedActive.instanceRef()).isEmpty();
        assertThat(roundTrippedActive.releasedAt()).isEmpty();

        Instant releasedAt = Instant.parse("2026-12-23T11:00:00Z");
        Rental terminated = Rental.reconstitute(
                22L, 12L, 9L, new ResourceVector(2, 2048, 20), RentalStatus.TERMINATED,
                new BigDecimal("1.5000"), new BigDecimal("3.00"), startsAt, expiresAt,
                new InstanceRef("sim-22-abc"), releasedAt);
        RentalEntity terminatedEntity = rentalMapper.toEntity(terminated, customerRef, offerRef);
        Rental roundTrippedTerminated = rentalMapper.toDomain(terminatedEntity);

        assertThat(roundTrippedTerminated.status()).isEqualTo(RentalStatus.TERMINATED);
        assertThat(roundTrippedTerminated.instanceRef()).contains(new InstanceRef("sim-22-abc"));
        assertThat(roundTrippedTerminated.releasedAt()).contains(releasedAt);
    }

    @Test
    void transactionAndMetricMappersRoundTripAllColumns() {
        RentalEntity rentalRef = new RentalEntity();
        rentalRef.setId(21L);
        Instant now = Instant.parse("2026-12-23T10:05:00Z");

        Transaction tx = Transaction.reconstitute(
                31L, 21L, new BigDecimal("3.00"), TransactionType.CHARGE, now);
        TransactionEntity txEntity = transactionMapper.toEntity(tx, rentalRef);
        Transaction roundTrippedTx = transactionMapper.toDomain(txEntity);

        assertThat(roundTrippedTx.id()).isEqualTo(31L);
        assertThat(roundTrippedTx.rentalId()).isEqualTo(21L);
        assertThat(roundTrippedTx.amount()).isEqualByComparingTo("3.00");
        assertThat(roundTrippedTx.type()).isEqualTo(TransactionType.CHARGE);
        assertThat(roundTrippedTx.createdAt()).isEqualTo(now);

        NodeEntity nodeRef = new NodeEntity();
        nodeRef.setId(3L);
        NodeMetric metric = NodeMetric.reconstitute(
                41L, 3L, now, NodeStatus.ONLINE, new BigDecimal("67.25"), 4096);
        NodeMetricEntity metricEntity = metricMapper.toEntity(metric, nodeRef);
        NodeMetric roundTrippedMetric = metricMapper.toDomain(metricEntity);

        assertThat(roundTrippedMetric.id()).isEqualTo(41L);
        assertThat(roundTrippedMetric.nodeId()).isEqualTo(3L);
        assertThat(roundTrippedMetric.status()).isEqualTo(NodeStatus.ONLINE);
        assertThat(roundTrippedMetric.cpuLoad()).isEqualByComparingTo("67.25");
        assertThat(roundTrippedMetric.ramUsedMb()).isEqualTo(4096);
    }
}
