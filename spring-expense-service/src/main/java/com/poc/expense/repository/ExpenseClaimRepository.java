package com.poc.expense.repository;

import com.poc.expense.entity.ExpenseClaim;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExpenseClaimRepository extends JpaRepository<ExpenseClaim, UUID> {
    List<ExpenseClaim> findByEmployeeIdOrderByCreatedAtDesc(UUID employeeId);
    List<ExpenseClaim> findByStatusOrderByCreatedAtAsc(String status);
}
