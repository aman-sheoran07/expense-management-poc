package com.poc.expense.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseItemResponse(UUID id, String category, String description,
                                  LocalDate expenseDate, BigDecimal amount, String currency) { }
