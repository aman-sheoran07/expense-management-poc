package com.poc.expense.repository;

import com.poc.expense.entity.Approval;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApprovalRepository extends JpaRepository<Approval, UUID> {
    List<Approval> findByClaimIdOrderByDecidedAtDesc(UUID claimId);
}
