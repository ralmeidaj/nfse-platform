package br.com.nfse.core.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NfseRequestDto(
        UUID requestId,
        String status,
        String externalRef,
        NfseDto nfse,
        String errorDetail,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
