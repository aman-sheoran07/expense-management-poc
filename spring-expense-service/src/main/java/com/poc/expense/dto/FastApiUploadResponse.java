package com.poc.expense.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record FastApiUploadResponse(
        String message,
        InvoiceMetadata invoice
) {
    public record InvoiceMetadata(
            @JsonProperty("invoice_id")
            String invoiceId,

            @JsonProperty("original_filename")
            String originalFilename,

            @JsonProperty("stored_filename")
            String storedFilename,

            @JsonProperty("content_type")
            String contentType,

            @JsonProperty("size_bytes")
            long sizeBytes,

            @JsonProperty("sha256")
            String sha256
    ) {
    }
}