package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.TipoIntegracaoConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TipoIntegracaoConfigRepository extends JpaRepository<TipoIntegracaoConfigEntity, UUID> {
    boolean existsByCodigo(String codigo);
    Optional<TipoIntegracaoConfigEntity> findByCodigo(String codigo);
    List<TipoIntegracaoConfigEntity> findAllByOrderByLabelAsc();
}
