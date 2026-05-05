package br.com.nfse.core.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NfseScheduleExecucaoDto(
        UUID id,
        UUID itemId,
        OffsetDateTime executadoEm,
        int tentativa,
        String status,
        UUID nfseRequestId,
        String erroDetalhe
) {}
