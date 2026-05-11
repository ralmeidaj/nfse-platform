package br.com.nfse.core.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record NfseScheduleItemDto(
        UUID id,
        String prestadorCnpj,
        String prestadorRazaoSocial,
        String prestadorNomeFantasia,
        String prestadorCodigoMunicipio,
        String tomadorCnpj,
        String tomadorCpf,
        String tomadorRazaoSocial,
        String tomadorEmail,
        String servicoCodigo,
        String servicoDiscriminacao,
        BigDecimal servicoValor,
        BigDecimal servicoAliquota,
        String servicoCodigoMunicipioIncidencia,
        String servicoCnae,
        boolean ativo,
        String statusCiclo,
        int tentativasCiclo,
        UUID nfseRequestId,
        String externalRef,
        OffsetDateTime createdAt
) {}
