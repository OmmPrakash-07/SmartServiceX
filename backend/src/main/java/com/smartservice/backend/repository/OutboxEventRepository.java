package com.smartservice.backend.repository;

import com.smartservice.backend.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    boolean existsByComplaintIdAndEventTypeAndAggregateVersion(Long complaintId, String eventType, long aggregateVersion);
    java.util.Optional<OutboxEvent> findByComplaintIdAndEventTypeAndAggregateVersion(Long complaintId, String eventType, long aggregateVersion);
    boolean existsByComplaintIdAndEventTypeAndStatusIn(Long complaintId, String eventType, java.util.Collection<String> statuses);
    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(String status);
    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);
    List<OutboxEvent> findByComplaintIdOrderByAggregateVersionAscCreatedAtAsc(Long complaintId);

    @Query(value = "SELECT e.* FROM outbox_events e WHERE ((e.status = 'PENDING' AND e.next_attempt_at <= CURRENT_TIMESTAMP) OR (e.status = 'PROCESSING' AND e.claimed_until <= CURRENT_TIMESTAMP)) AND NOT EXISTS (SELECT 1 FROM outbox_events prior WHERE prior.complaint_id = e.complaint_id AND prior.aggregate_version < e.aggregate_version AND prior.status NOT IN ('COMPLETED', 'SUPERSEDED')) ORDER BY e.created_at, e.id LIMIT :batchSize FOR UPDATE OF e SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> claimReadyBatch(@Param("batchSize") int batchSize);

    @Query(value = "SELECT e.* FROM outbox_events e WHERE e.id = :eventId AND ((e.status = 'PENDING' AND e.next_attempt_at <= CURRENT_TIMESTAMP) OR (e.status = 'PROCESSING' AND e.claimed_until <= CURRENT_TIMESTAMP)) AND NOT EXISTS (SELECT 1 FROM outbox_events prior WHERE prior.complaint_id = e.complaint_id AND prior.aggregate_version < e.aggregate_version AND prior.status NOT IN ('COMPLETED', 'SUPERSEDED')) FOR UPDATE OF e SKIP LOCKED", nativeQuery = true)
    java.util.Optional<OutboxEvent> claimReadyEvent(@Param("eventId") UUID eventId);
}
