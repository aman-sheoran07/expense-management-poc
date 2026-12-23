package com.poc.expense.dto;

import java.time.Instant;
import java.util.UUID;

public record InvoiceResponse(
        UUID id,
        UUID claimId,
        String originalFilename,
        String storedFilename,
        String contentType,
        long fileSize,
        String checksum,
        String processingStatus,
        Instant uploadedAt
) {
}