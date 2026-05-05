package br.com.nfse.core.dto;

import jakarta.validation.constraints.*;

public record UpdateScheduleRequest(
        @NotBlank @Size(max = 150) String nome,
        @Min(1) @Max(28) int diaExecucao,
        @Min(1) @Max(10) int maxTentativas,
        boolean ativo
) {}
