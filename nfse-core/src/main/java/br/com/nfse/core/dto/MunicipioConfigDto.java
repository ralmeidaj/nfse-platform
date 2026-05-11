package br.com.nfse.core.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MunicipioConfigDto(
        UUID id,
        String codigoIbge,
        String nome,
        String tipoIntegracao,
        String urlHomologacao,
        String urlProducao,
        boolean ativo,
        OffsetDateTime createdAt
) {}
