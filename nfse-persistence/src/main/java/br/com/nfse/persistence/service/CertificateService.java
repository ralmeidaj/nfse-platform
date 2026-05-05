package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.CertificateInfoDto;
import br.com.nfse.core.exception.NfseException;
import br.com.nfse.core.exception.ResourceNotFoundException;
import br.com.nfse.core.service.CertificateEncryptionService;
import br.com.nfse.persistence.entity.CertificateEntity;
import br.com.nfse.persistence.entity.TenantEntity;
import br.com.nfse.persistence.repository.CertificateRepository;
import br.com.nfse.persistence.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CertificateService {

    private final CertificateRepository certificateRepository;
    private final TenantRepository tenantRepository;
    private final CertificateEncryptionService encryptionService;

    @Transactional
    public void uploadCertificate(UUID tenantId, byte[] pkcs12Bytes, String password) {
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId.toString()));

        X509Certificate cert = extractCertificate(pkcs12Bytes, password);
        LocalDate validFrom = cert.getNotBefore().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate validUntil = cert.getNotAfter().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();

        if (validUntil.isBefore(LocalDate.now())) {
            throw new NfseException("EXPIRED_CERTIFICATE", "Certificado já expirado em: " + validUntil);
        }

        certificateRepository.findFirstByTenantIdAndActiveTrueOrderByCreatedAtDesc(tenantId)
                .ifPresent(prev -> {
                    prev.setActive(false);
                    certificateRepository.save(prev);
                });

        CertificateEntity entity = CertificateEntity.builder()
                .tenant(tenant)
                .contentEncrypted(encryptionService.encrypt(pkcs12Bytes))
                .passwordEncrypted(encryptionService.encryptPassword(password))
                .subjectDn(cert.getSubjectX500Principal().getName())
                .validFrom(validFrom)
                .validUntil(validUntil)
                .build();
        certificateRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<CertificateInfoDto> getCertificateInfo(UUID tenantId) {
        return certificateRepository
                .findFirstByTenantIdAndActiveTrueOrderByCreatedAtDesc(tenantId)
                .map(e -> new CertificateInfoDto(e.getId(), e.getSubjectDn(), e.getValidFrom(), e.getValidUntil(), e.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public byte[] getDecryptedCertificateContent(UUID tenantId) {
        CertificateEntity cert = getActiveCertificate(tenantId);
        return encryptionService.decrypt(cert.getContentEncrypted());
    }

    @Transactional(readOnly = true)
    public String getDecryptedCertificatePassword(UUID tenantId) {
        CertificateEntity cert = getActiveCertificate(tenantId);
        return encryptionService.decryptPassword(cert.getPasswordEncrypted());
    }

    private CertificateEntity getActiveCertificate(UUID tenantId) {
        return certificateRepository
                .findFirstByTenantIdAndActiveTrueOrderByCreatedAtDesc(tenantId)
                .orElseThrow(() -> new NfseException("NO_ACTIVE_CERTIFICATE",
                        "Nenhum certificado ativo para o tenant: " + tenantId));
    }

    private X509Certificate extractCertificate(byte[] pkcs12Bytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12Bytes), password.toCharArray());
            String alias = ks.aliases().nextElement();
            return (X509Certificate) ks.getCertificate(alias);
        } catch (Exception e) {
            throw new NfseException("INVALID_CERTIFICATE", "Certificado .p12 inválido ou senha incorreta", e);
        }
    }
}
