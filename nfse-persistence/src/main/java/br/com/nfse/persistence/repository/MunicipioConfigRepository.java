package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.MunicipioConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MunicipioConfigRepository extends JpaRepository<MunicipioConfigEntity, UUID> {
    Optional<MunicipioConfigEntity> findByCodigoIbge(String codigoIbge);
    boolean existsByCodigoIbge(String codigoIbge);
}
