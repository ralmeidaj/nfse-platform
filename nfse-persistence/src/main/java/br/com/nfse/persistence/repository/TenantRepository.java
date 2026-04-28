package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.TenantEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<TenantEntity, UUID> {

    Optional<TenantEntity> findByApiKeyHash(String apiKeyHash);

    Optional<TenantEntity> findByCnpj(String cnpj);

    boolean existsByCnpj(String cnpj);
}
