package br.com.nfse.api.security;

import java.util.UUID;

public record TenantPrincipal(UUID tenantId, String cnpj) {}
