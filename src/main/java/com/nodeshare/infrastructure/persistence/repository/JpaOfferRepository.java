package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.ServiceType;
import com.nodeshare.infrastructure.persistence.entity.OfferEntity;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link OfferEntity} records.
 */
public interface JpaOfferRepository extends JpaRepository<OfferEntity, Long> {

    @Query("SELECT o.node.id FROM OfferEntity o WHERE o.id = :offerId")
    Optional<Long> findNodeIdByOfferId(@Param("offerId") Long offerId);

    List<OfferEntity> findByNodeIdOrderByIdAsc(Long nodeId);

    @Query("SELECT o FROM OfferEntity o WHERE o.node.owner.id = :ownerId ORDER BY o.id ASC")
    List<OfferEntity> findByOwnerIdOrderByIdAsc(@Param("ownerId") Long ownerId);

    @Query("""
            SELECT o
            FROM OfferEntity o
            WHERE o.enabled = true
              AND o.node.status = :nodeStatus
              AND o.maxCpu >= :minCpu
              AND o.maxRam >= :minRam
              AND o.maxDisk >= :minDisk
              AND o.hourlyRate <= :maxRate
            ORDER BY o.hourlyRate ASC, o.id ASC
            """)
    List<OfferEntity> findAvailableOffersAllTypes(
            @Param("nodeStatus") NodeStatus nodeStatus,
            @Param("minCpu") int minCpu,
            @Param("minRam") int minRam,
            @Param("minDisk") int minDisk,
            @Param("maxRate") BigDecimal maxRate);

    @Query("""
            SELECT o
            FROM OfferEntity o
            WHERE o.enabled = true
              AND o.node.status = :nodeStatus
              AND o.serviceType = :serviceType
              AND o.maxCpu >= :minCpu
              AND o.maxRam >= :minRam
              AND o.maxDisk >= :minDisk
              AND o.hourlyRate <= :maxRate
            ORDER BY o.hourlyRate ASC, o.id ASC
            """)
    List<OfferEntity> findAvailableOffersByServiceType(
            @Param("nodeStatus") NodeStatus nodeStatus,
            @Param("serviceType") ServiceType serviceType,
            @Param("minCpu") int minCpu,
            @Param("minRam") int minRam,
            @Param("minDisk") int minDisk,
            @Param("maxRate") BigDecimal maxRate);
}
