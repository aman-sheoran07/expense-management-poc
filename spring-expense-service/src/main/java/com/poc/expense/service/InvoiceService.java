
package com.poc.expense.service;

import com.poc.expense.dto.FastApiUploadResponse;
import com.poc.expense.dto.InvoiceResponse;
import com.poc.expense.entity.Invoice;
import com.poc.expense.exception.BusinessRuleException;
import com.poc.expense.repository.InvoiceRepository;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvoiceService {

    private static final Logger log =
            LoggerFactory.getLogger(InvoiceService.class);

    private final InvoiceRepository invoices;
    private final ClaimService claims;
    private final RestClient restClient;

    public InvoiceService(
            InvoiceRepository invoices,
            ClaimService claims,
            RestClient.Builder restClientBuilder,
            @Value("${invoice.processing.base-url}") String fastApiBaseUrl) {

        this.invoices = invoices;
        this.claims = claims;

        // Force HTTP/1.1 to avoid HTTP/2 upgrade compatibility issues.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(Duration.ofSeconds(30));

        this.restClient = restClientBuilder
                .baseUrl(fastApiBaseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public InvoiceResponse upload(
            UserDetails user,
            UUID claimId,
            MultipartFile file) {

        // Validate the uploaded file before performing database lookups.
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please select a non-empty invoice file"
            );
        }

        var claim = claims.getMine(user, claimId);

        if (!"DRAFT".equals(claim.status())) {
            throw new BusinessRuleException(
                    "Invoices can only be uploaded to DRAFT claims"
            );
        }

        String filename = StringUtils.hasText(file.getOriginalFilename())
                ? StringUtils.cleanPath(file.getOriginalFilename())
                : "invoice";

        MultipartBodyBuilder bodyBuilder = new MultipartBodyBuilder();

        bodyBuilder.part("file", file.getResource())
                .filename(filename)
                .contentType(MediaType.APPLICATION_OCTET_STREAM);

        FastApiUploadResponse response;

        try {
            response = restClient.post()
                    .uri("/api/v1/invoices/upload")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(bodyBuilder.build())
                    .retrieve()
                    .body(FastApiUploadResponse.class);

        } catch (RestClientResponseException exception) {

            log.error(
                    "FastAPI rejected invoice upload. Status: {}, Response: {}",
                    exception.getStatusCode(),
                    exception.getResponseBodyAsString()
            );

            // Preserve upstream client errors, including duplicate detection.
            HttpStatusCode status =
                    exception.getStatusCode().is4xxClientError()
                            ? exception.getStatusCode()
                            : HttpStatus.BAD_GATEWAY;

            throw new ResponseStatusException(
                    status,
                    "Invoice processing failed",
                    exception
            );

        } catch (RestClientException exception) {

            log.error(
                    "Could not communicate with invoice processing service",
                    exception
            );

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Could not communicate with the invoice processing service",
                    exception
            );
        }

        if (response == null || response.invoice() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Invoice processing service returned an invalid response"
            );
        }

        FastApiUploadResponse.InvoiceMetadata metadata = response.invoice();

        Invoice invoice = new Invoice();

        try {
            invoice.setId(UUID.fromString(metadata.invoiceId()));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Invoice processing service returned an invalid invoice ID",
                    exception
            );
        }

        invoice.setClaimId(claimId);
        invoice.setOriginalFilename(metadata.originalFilename());
        invoice.setStoredFilename(metadata.storedFilename());

        // Store a relative path. The storage root is configured separately.
        invoice.setFilePath(metadata.storedFilename());

        invoice.setContentType(metadata.contentType());
        invoice.setFileSize(metadata.sizeBytes());
        invoice.setChecksum(metadata.sha256());
        invoice.setProcessingStatus("VALID");

        try {
            Invoice savedInvoice = invoices.saveAndFlush(invoice);
            return toResponse(savedInvoice);

        } catch (DataIntegrityViolationException exception) {

            log.error(
                    "Invoice metadata persistence failed for claim {}",
                    claimId,
                    exception
            );

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This invoice already exists or conflicts with an existing invoice record",
                    exception
            );
        }
    }

    public List<InvoiceResponse> list(
            UserDetails user,
            UUID claimId) {

        // Verify that the claim belongs to the authenticated employee.
        claims.getMine(user, claimId);

        return invoices.findByClaimIdOrderByUploadedAtDesc(claimId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private InvoiceResponse toResponse(Invoice invoice) {

        return new InvoiceResponse(
                invoice.getId(),
                invoice.getClaimId(),
                invoice.getOriginalFilename(),
                invoice.getStoredFilename(),
                invoice.getContentType(),
                invoice.getFileSize(),
                invoice.getChecksum(),
                invoice.getProcessingStatus(),
                invoice.getUploadedAt()
        );
    }
}
