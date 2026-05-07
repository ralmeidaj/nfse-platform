package br.com.nfse.core.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TenantDto(
        UUID id,
        String name,
        String cnpj,
        String status,
        String plan,
        OffsetDateTime createdAt,
        String webhookUrl,
        String username,
        String nomeFantasia,
        String email,
        String codigoMunicipio,
        String opSimpNac,
        String tipoIntegracao,
        String inscricaoMunicipal,
        String webissUrlHomologacao,
        String webissUrlProducao
) {}
