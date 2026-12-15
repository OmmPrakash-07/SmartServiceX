package com.smartservice.backend.repository;

import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.entity.ComplaintStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Complaint c where c.id = :id")
    java.util.Optional<Complaint> findByIdForUpdate(@Param("id") Long id);

    List<Complaint> findByUserId(Long userId);
    java.util.Optional<Complaint> findByIdAndUserId(Long id, Long userId);
    java.util.Optional<Complaint> findByIdempotencyKey(String idempotencyKey);

    @Query("select c from Complaint c join fetch c.user where c.id = :id")
    java.util.Optional<Complaint> findByIdWithUser(@Param("id") Long id);

    List<Complaint> findByStatus(ComplaintStatus status);

    List<Complaint> findByCategory(String category);
}
