package com.poc.expense.repository;

import com.poc.expense.entity.ExpenseItem;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExpenseItemRepository extends JpaRepository<ExpenseItem, UUID> {
    List<ExpenseItem> findByClaimIdOrderByExpenseDateAsc(UUID claimId);
}
