package br.com.nfse.core.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record NfseScheduleDto(
        UUID id,
        String nome,
        int diaExecucao,
        boolean ativo,
        int maxTentativas,
        LocalDate proximoEnvio,
        OffsetDateTime createdAt,
        List<NfseScheduleItemDto> items
) {}
