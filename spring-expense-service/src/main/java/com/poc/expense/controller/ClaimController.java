package com.poc.expense.controller;

import com.poc.expense.dto.AddExpenseItemRequest;
import com.poc.expense.dto.ClaimResponse;
import com.poc.expense.dto.CreateClaimRequest;
import com.poc.expense.dto.UpdateClaimRequest;
import com.poc.expense.service.ClaimService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/claims")
public class ClaimController {
    private final ClaimService service;
    public ClaimController(ClaimService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<ClaimResponse> create(@AuthenticationPrincipal UserDetails user,
                                                @Valid @RequestBody CreateClaimRequest request) {
        ClaimResponse created = service.create(user, request);
        return ResponseEntity.created(URI.create("/api/v1/claims/" + created.id())).body(created);
    }
    @GetMapping("/my")
    public List<ClaimResponse> mine(@AuthenticationPrincipal UserDetails user) { return service.mine(user); }
    @GetMapping("/{claimId}")
    public ClaimResponse get(@AuthenticationPrincipal UserDetails user, @PathVariable UUID claimId) {
        return service.getMine(user, claimId);
    }
    @PutMapping("/{claimId}")
    public ClaimResponse update(@AuthenticationPrincipal UserDetails user, @PathVariable UUID claimId,
                                @Valid @RequestBody UpdateClaimRequest request) {
        return service.update(user, claimId, request);
    }
    @DeleteMapping("/{claimId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal UserDetails user, @PathVariable UUID claimId) {
        service.delete(user, claimId); return ResponseEntity.noContent().build();
    }
    @PostMapping("/{claimId}/items")
    public ClaimResponse addItem(@AuthenticationPrincipal UserDetails user, @PathVariable UUID claimId,
                                 @Valid @RequestBody AddExpenseItemRequest request) {
        return service.addItem(user, claimId, request);
    }
    @DeleteMapping("/{claimId}/items/{itemId}")
    public ClaimResponse removeItem(@AuthenticationPrincipal UserDetails user, @PathVariable UUID claimId,
                                    @PathVariable UUID itemId) {
        return service.removeItem(user, claimId, itemId);
    }
    @PostMapping("/{claimId}/submit")
    public ClaimResponse submit(@AuthenticationPrincipal UserDetails user, @PathVariable UUID claimId) {
        return service.submit(user, claimId);
    }
}
