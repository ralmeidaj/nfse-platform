package br.com.nfse.core.dto;

public record CreateTenantResponse(
        TenantDto tenant,
        String rawApiKey
) {}
