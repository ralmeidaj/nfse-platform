package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.CertificateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CertificateRepository extends JpaRepository<CertificateEntity, UUID> {

    Optional<CertificateEntity> findFirstByTenantIdAndActiveTrueOrderByCreatedAtDesc(UUID tenantId);

    Optional<CertificateEntity> findFirstByActiveTrueOrderByCreatedAtDesc();
}
