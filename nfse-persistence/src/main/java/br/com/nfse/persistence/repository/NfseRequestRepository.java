package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.NfseRequestEntity;
import br.com.nfse.persistence.entity.NfseRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NfseRequestRepository extends JpaRepository<NfseRequestEntity, UUID> {

    Optional<NfseRequestEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    List<NfseRequestEntity> findTop10ByStatusOrderByCreatedAtAsc(NfseRequestStatus status);

    Page<NfseRequestEntity> findByTenantIdAndCreatedAtBetween(
            UUID tenantId, OffsetDateTime start, OffsetDateTime end, Pageable pageable);

    @Query("SELECT r FROM NfseRequestEntity r WHERE r.status = :#{T(br.com.nfse.persistence.entity.NfseRequestStatus).PENDING} AND r.attemptCount < 3 ORDER BY r.createdAt ASC")
    List<NfseRequestEntity> findPendingForProcessing(Pageable pageable);

    @Query("SELECT r FROM NfseRequestEntity r WHERE r.status = :#{T(br.com.nfse.persistence.entity.NfseRequestStatus).PROCESSING} AND r.govbrProtocol IS NOT NULL ORDER BY r.updatedAt ASC")
    List<NfseRequestEntity> findProcessingWithProtocol(Pageable pageable);
}
