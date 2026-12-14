package com.smartservice.backend.repository;

import com.smartservice.backend.entity.ReconciliationOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReconciliationOperationRepository extends JpaRepository<ReconciliationOperation, UUID> {
    Optional<ReconciliationOperation> findByIdempotencyKey(String idempotencyKey);
    List<ReconciliationOperation> findByComplaintIdOrderByCreatedAtDesc(Long complaintId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReconciliationOperation r where r.id = :id")
    Optional<ReconciliationOperation> findByIdForUpdate(@Param("id") UUID id);
}
