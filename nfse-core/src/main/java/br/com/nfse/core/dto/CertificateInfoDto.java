package br.com.nfse.core.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CertificateInfoDto(
        UUID id,
        String subjectDn,
        LocalDate validFrom,
        LocalDate validUntil,
        OffsetDateTime createdAt
) {}
