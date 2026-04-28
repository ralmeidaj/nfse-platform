package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.NfseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NfseRepository extends JpaRepository<NfseEntity, UUID> {

    Optional<NfseEntity> findByRequestId(UUID requestId);

    Optional<NfseEntity> findByTenantIdAndNfseNumber(UUID tenantId, String nfseNumber);

    Page<NfseEntity> findByTenantIdAndIssuedAtBetweenOrderByIssuedAtDesc(
            UUID tenantId, OffsetDateTime start, OffsetDateTime end, Pageable pageable);

    @Query("SELECT n FROM NfseEntity n WHERE n.pdfUrl IS NOT NULL AND n.pdfContent IS NULL")
    List<NfseEntity> findWithPendingPdfDownload(Pageable pageable);
}
