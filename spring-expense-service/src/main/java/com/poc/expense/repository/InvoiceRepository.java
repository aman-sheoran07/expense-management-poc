package com.poc.expense.repository;

import com.poc.expense.entity.Invoice;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    List<Invoice> findByClaimIdOrderByUploadedAtDesc(UUID claimId);
    Optional<Invoice> findByChecksum(String checksum);
}
