package com.poc.expense.controller;

import com.poc.expense.dto.InvoiceResponse;
import com.poc.expense.service.InvoiceService;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/claims/{claimId}/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<InvoiceResponse> upload(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable UUID claimId,
            @RequestPart("file") MultipartFile file) {

        InvoiceResponse invoice = invoiceService.upload(user, claimId, file);

        return ResponseEntity
                .created(URI.create("/api/v1/claims/" + claimId
                        + "/invoices/" + invoice.id()))
                .body(invoice);
    }

    @GetMapping
    public List<InvoiceResponse> list(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable UUID claimId) {

        return invoiceService.list(user, claimId);
    }
}