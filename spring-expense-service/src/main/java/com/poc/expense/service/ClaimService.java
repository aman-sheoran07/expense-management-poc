package com.poc.expense.service;

import com.poc.expense.dto.*;
import com.poc.expense.entity.Employee;
import com.poc.expense.entity.ExpenseClaim;
import com.poc.expense.entity.ExpenseItem;
import com.poc.expense.entity.UserAccount;
import com.poc.expense.exception.BusinessRuleException;
import com.poc.expense.exception.ResourceNotFoundException;
import com.poc.expense.repository.EmployeeRepository;
import com.poc.expense.repository.ExpenseClaimRepository;
import com.poc.expense.repository.ExpenseItemRepository;
import com.poc.expense.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {
    private final UserAccountRepository users;
    private final EmployeeRepository employees;
    private final ExpenseClaimRepository claims;
    private final ExpenseItemRepository items;

    public ClaimService(UserAccountRepository users, EmployeeRepository employees,
                        ExpenseClaimRepository claims, ExpenseItemRepository items) {
        this.users = users; this.employees = employees; this.claims = claims; this.items = items;
    }

    @Transactional
    public ClaimResponse create(UserDetails principal, CreateClaimRequest request) {
        Employee employee = employeeFor(principal);
        ExpenseClaim claim = new ExpenseClaim();
        claim.setClaimNumber("CLM-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        claim.setEmployeeId(employee.getId());
        claim.setTitle(request.title().trim());
        claim.setDescription(clean(request.description()));
        claim.setCurrency(request.currency());
        claim.setTotalAmount(BigDecimal.ZERO);
        claim.setStatus("DRAFT");
        return response(claims.save(claim));
    }

    @Transactional(readOnly = true)
    public List<ClaimResponse> mine(UserDetails principal) {
        Employee employee = employeeFor(principal);
        return claims.findByEmployeeIdOrderByCreatedAtDesc(employee.getId()).stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public ClaimResponse getMine(UserDetails principal, UUID claimId) {
        return response(ownedClaim(principal, claimId));
    }

    @Transactional
    public ClaimResponse update(UserDetails principal, UUID claimId, UpdateClaimRequest request) {
        ExpenseClaim claim = ownedClaim(principal, claimId);
        requireDraft(claim);
        if (!items.findByClaimIdOrderByExpenseDateAsc(claimId).isEmpty()
                && !claim.getCurrency().equals(request.currency())) {
            throw new BusinessRuleException("Currency cannot be changed after expense items are added");
        }
        claim.setTitle(request.title().trim());
        claim.setDescription(clean(request.description()));
        claim.setCurrency(request.currency());
        return response(claims.save(claim));
    }

    @Transactional
    public void delete(UserDetails principal, UUID claimId) {
        ExpenseClaim claim = ownedClaim(principal, claimId);
        requireDraft(claim);
        claims.delete(claim);
    }

    @Transactional
    public ClaimResponse addItem(UserDetails principal, UUID claimId, AddExpenseItemRequest request) {
        ExpenseClaim claim = ownedClaim(principal, claimId);
        requireDraft(claim);
        if (!claim.getCurrency().equals(request.currency())) {
            throw new BusinessRuleException("Expense item currency must match claim currency");
        }
        ExpenseItem item = new ExpenseItem();
        item.setClaimId(claimId);
        item.setCategory(request.category().trim());
        item.setDescription(request.description().trim());
        item.setExpenseDate(request.expenseDate());
        item.setAmount(request.amount());
        item.setCurrency(request.currency());
        items.save(item);
        recalculate(claim);
        return response(claims.save(claim));
    }

    @Transactional
    public ClaimResponse removeItem(UserDetails principal, UUID claimId, UUID itemId) {
        ExpenseClaim claim = ownedClaim(principal, claimId);
        requireDraft(claim);
        ExpenseItem item = items.findById(itemId)
                .filter(existing -> existing.getClaimId().equals(claimId))
                .orElseThrow(() -> new ResourceNotFoundException("Expense item not found"));
        items.delete(item);
        recalculate(claim);
        return response(claims.save(claim));
    }

    @Transactional
    public ClaimResponse submit(UserDetails principal, UUID claimId) {
        ExpenseClaim claim = ownedClaim(principal, claimId);
        requireDraft(claim);
        List<ExpenseItem> claimItems = items.findByClaimIdOrderByExpenseDateAsc(claimId);
        if (claimItems.isEmpty() || claim.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("A claim must contain at least one valid expense item before submission");
        }
        claim.setStatus("SUBMITTED");
        claim.setSubmittedAt(Instant.now());
        return response(claims.save(claim));
    }

    private Employee employeeFor(UserDetails principal) {
        UserAccount user = users.findByUsername(principal.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user account not found"));
        return employees.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found"));
    }

    private ExpenseClaim ownedClaim(UserDetails principal, UUID claimId) {
        Employee employee = employeeFor(principal);
        ExpenseClaim claim = claims.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense claim not found"));
        if (!claim.getEmployeeId().equals(employee.getId())) {
            throw new ResourceNotFoundException("Expense claim not found");
        }
        return claim;
    }

    private void requireDraft(ExpenseClaim claim) {
        if (!"DRAFT".equals(claim.getStatus())) {
            throw new BusinessRuleException("Only DRAFT claims can be modified or submitted");
        }
    }

    private void recalculate(ExpenseClaim claim) {
        BigDecimal total = items.findByClaimIdOrderByExpenseDateAsc(claim.getId()).stream()
                .map(ExpenseItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        claim.setTotalAmount(total);
    }

    private ClaimResponse response(ExpenseClaim claim) {
        List<ExpenseItemResponse> itemResponses = items.findByClaimIdOrderByExpenseDateAsc(claim.getId())
                .stream().map(item -> new ExpenseItemResponse(item.getId(), item.getCategory(),
                        item.getDescription(), item.getExpenseDate(), item.getAmount(), item.getCurrency())).toList();
        return new ClaimResponse(claim.getId(), claim.getClaimNumber(), claim.getTitle(), claim.getDescription(),
                claim.getTotalAmount(), claim.getCurrency(), claim.getStatus(), claim.getSubmittedAt(),
                claim.getCreatedAt(), claim.getUpdatedAt(), itemResponses);
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
