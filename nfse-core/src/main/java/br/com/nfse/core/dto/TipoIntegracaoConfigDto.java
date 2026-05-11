package br.com.nfse.core.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TipoIntegracaoConfigDto(
        UUID id,
        String codigo,
        String label,
        String descricao,
        String cor,
        boolean ativo,
        OffsetDateTime createdAt
) {}
