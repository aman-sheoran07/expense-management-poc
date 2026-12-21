package com.poc.expense.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ClaimResponse(UUID id, String claimNumber, String title, String description,
                            BigDecimal totalAmount, String currency, String status,
                            Instant submittedAt, Instant createdAt, Instant updatedAt,
                            List<ExpenseItemResponse> items) { }
