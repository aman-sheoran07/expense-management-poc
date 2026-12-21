package com.poc.expense.repository;

import com.poc.expense.entity.ReimbursementBatch;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ReimbursementBatchRepository extends JpaRepository<ReimbursementBatch, UUID> {
    Optional<ReimbursementBatch> findByBatchNumber(String batchNumber);
}
