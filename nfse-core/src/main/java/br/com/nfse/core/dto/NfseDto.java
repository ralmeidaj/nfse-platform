package br.com.nfse.core.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NfseDto(
        UUID id,
        String nfseNumber,
        String verificationCode,
        String pdfUrl,
        String ambiente,
        OffsetDateTime issuedAt,
        String govbrEmissionResponse,
        OffsetDateTime cancelledAt,
        String cancellationMotivo,
        String cancellationXmlSigned,
        String govbrCancellationResponse
) {}
