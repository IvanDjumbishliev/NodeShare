package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.domain.model.RentalStatus;
import com.nodeshare.infrastructure.persistence.entity.RentalEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link RentalEntity} records.
 */
public interface JpaRentalRepository extends JpaRepository<RentalEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RentalEntity r WHERE r.id = :id")
    Optional<RentalEntity> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT r.offer.node.id FROM RentalEntity r WHERE r.id = :rentalId")
    Optional<Long> findNodeIdByRentalId(@Param("rentalId") Long rentalId);

    List<RentalEntity> findByCustomerIdOrderByIdDesc(Long customerId);

    @Query("SELECT r FROM RentalEntity r WHERE r.offer.node.id = :nodeId ORDER BY r.id DESC")
    List<RentalEntity> findByNodeIdOrderByIdDesc(@Param("nodeId") Long nodeId);

    @Query("""
            SELECT new com.nodeshare.infrastructure.persistence.repository.NodeAllocationSumRow(
                r.offer.node.id,
                COALESCE(SUM(r.cpu), 0L),
                COALESCE(SUM(r.ram), 0L),
                COALESCE(SUM(r.disk), 0L)
            )
            FROM RentalEntity r
            WHERE r.offer.node.id IN :nodeIds
              AND r.status = :status
            GROUP BY r.offer.node.id
            """)
    List<NodeAllocationSumRow> sumAllocationsByNodeIdsAndStatus(
            @Param("nodeIds") Collection<Long> nodeIds,
            @Param("status") RentalStatus status);

    @Query("""
            SELECT r.id
            FROM RentalEntity r
            WHERE r.status = :status
              AND r.expiresAt <= :now
            ORDER BY r.expiresAt ASC, r.id ASC
            """)
    List<Long> findIdsByStatusAndExpiresAtLessThanEqual(
            @Param("status") RentalStatus status,
            @Param("now") Instant now);
}
