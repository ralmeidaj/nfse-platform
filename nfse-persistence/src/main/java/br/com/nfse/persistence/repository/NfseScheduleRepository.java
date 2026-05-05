package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.NfseScheduleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NfseScheduleRepository extends JpaRepository<NfseScheduleEntity, UUID> {

    List<NfseScheduleEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    Optional<NfseScheduleEntity> findByIdAndTenantId(UUID id, UUID tenantId);
}
