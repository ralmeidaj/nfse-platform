package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.MunicipioDto;
import br.com.nfse.core.port.GovBrNfsePort;
import br.com.nfse.core.service.CertificateEncryptionService;
import br.com.nfse.persistence.entity.CertificateEntity;
import br.com.nfse.persistence.repository.CertificateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class MunicipioService {

    private final GovBrNfsePort govBrNfsePort;
    private final CertificateRepository certificateRepository;
    private final CertificateEncryptionService encryptionService;

    @Value("${nfse.govbr.ambiente:HOMOLOGACAO}")
    private String ambiente;

    @Value("${nfse.municipios.cache-enabled:false}")
    private boolean cacheEnabled;

    private volatile List<MunicipioDto> cache = List.of();
    private volatile OffsetDateTime lastAttemptedAt;

    public List<MunicipioDto> list(String uf, String nome) {
        if (cacheEnabled && cache.isEmpty() && shouldAttemptRefresh()) {
            refresh();
        }
        return cache.stream()
                .filter(m -> uf == null || m.uf().equalsIgnoreCase(uf))
                .filter(m -> nome == null || m.nome().toLowerCase().contains(nome.toLowerCase()))
                .toList();
    }

    private boolean shouldAttemptRefresh() {
        if (lastAttemptedAt == null) return true;
        return lastAttemptedAt.isBefore(OffsetDateTime.now().minusMinutes(5));
    }

    @Scheduled(fixedDelayString = "${nfse.municipios.cache-refresh-ms:86400000}")
    public void refresh() {
        if (!cacheEnabled) return;
        lastAttemptedAt = OffsetDateTime.now();

        CertificateEntity certEntity = certificateRepository.findFirstByActiveTrueOrderByCreatedAtDesc()
                .orElse(null);
        if (certEntity == null) {
            log.warn("Nenhum certificado ativo disponível para consultar municípios no gov.br");
            return;
        }

        try {
            byte[] certContent = encryptionService.decrypt(certEntity.getContentEncrypted());
            String certPassword = encryptionService.decryptPassword(certEntity.getPasswordEncrypted());
            List<MunicipioDto> municipios = govBrNfsePort.listMunicipios(ambiente, certContent, certPassword);
            cache = municipios;
            log.info("Cache de municípios atualizado: {} municípios", municipios.size());
        } catch (Exception e) {
            log.error("Falha ao atualizar cache de municípios do gov.br: {}", e.getMessage(), e);
        }
    }
}
