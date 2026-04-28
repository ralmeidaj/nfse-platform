package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.CreateTenantRequest;
import br.com.nfse.core.dto.CreateTenantResponse;
import br.com.nfse.core.dto.TenantDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import br.com.nfse.core.exception.NfseException;
import br.com.nfse.core.exception.ResourceNotFoundException;
import br.com.nfse.persistence.entity.TenantEntity;
import br.com.nfse.persistence.entity.TenantStatus;
import br.com.nfse.persistence.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantRepository tenantRepository;

    @Transactional
    public CreateTenantResponse create(CreateTenantRequest request) {
        if (tenantRepository.existsByCnpj(request.cnpj())) {
            throw new NfseException("CNPJ_ALREADY_EXISTS", "CNPJ já cadastrado: " + request.cnpj());
        }
        String rawApiKey = generateApiKey();
        TenantEntity entity = TenantEntity.builder()
                .name(request.name())
                .cnpj(request.cnpj())
                .apiKeyHash(hashApiKey(rawApiKey))
                .plan(request.plan() != null ? request.plan() : "BASIC")
                .status(TenantStatus.ACTIVE)
                .build();
        tenantRepository.save(entity);
        return new CreateTenantResponse(toDto(entity), rawApiKey);
    }

    @Transactional
    public TenantDto updateWebhook(UUID tenantId, String webhookUrl) {
        TenantEntity entity = findEntityById(tenantId);
        entity.setWebhookUrl(webhookUrl);
        if (entity.getWebhookSecret() == null) {
            entity.setWebhookSecret(generateWebhookSecret());
        }
        tenantRepository.save(entity);
        return toDto(entity);
    }

    @Transactional(readOnly = true)
    public String getWebhookSecret(UUID tenantId) {
        return findEntityById(tenantId).getWebhookSecret();
    }

    @Transactional
    public String rotateApiKey(UUID tenantId) {
        TenantEntity entity = findEntityById(tenantId);
        String rawApiKey = generateApiKey();
        entity.setApiKeyHash(hashApiKey(rawApiKey));
        tenantRepository.save(entity);
        return rawApiKey;
    }

    @Transactional(readOnly = true)
    public TenantDto findById(UUID id) {
        return toDto(findEntityById(id));
    }

    @Transactional(readOnly = true)
    public Page<TenantDto> listAll(Pageable pageable) {
        return tenantRepository.findAll(pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public TenantEntity findEntityByApiKeyHash(String apiKeyHash) {
        return tenantRepository.findByApiKeyHash(apiKeyHash)
                .orElseThrow(() -> new NfseException("INVALID_API_KEY", "API key inválida"));
    }

    public String hashApiKey(String rawApiKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawApiKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private TenantEntity findEntityById(UUID id) {
        return tenantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", id.toString()));
    }

    private String generateApiKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String generateWebhookSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private TenantDto toDto(TenantEntity e) {
        return new TenantDto(e.getId(), e.getName(), e.getCnpj(),
                e.getStatus().name(), e.getPlan(), e.getCreatedAt(), e.getWebhookUrl());
    }
}
