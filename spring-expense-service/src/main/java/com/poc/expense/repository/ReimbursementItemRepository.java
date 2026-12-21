package com.poc.expense.repository;

import com.poc.expense.entity.ReimbursementItem;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReimbursementItemRepository extends JpaRepository<ReimbursementItem, UUID> {
    List<ReimbursementItem> findByBatchId(UUID batchId);
}
