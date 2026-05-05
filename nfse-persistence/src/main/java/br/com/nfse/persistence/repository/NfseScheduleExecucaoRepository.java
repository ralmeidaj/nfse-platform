package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.NfseScheduleExecucaoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NfseScheduleExecucaoRepository extends JpaRepository<NfseScheduleExecucaoEntity, UUID> {

    List<NfseScheduleExecucaoEntity> findByScheduleIdOrderByExecutadoEmDesc(UUID scheduleId);

    List<NfseScheduleExecucaoEntity> findByItemIdOrderByExecutadoEmDesc(UUID itemId);
}
