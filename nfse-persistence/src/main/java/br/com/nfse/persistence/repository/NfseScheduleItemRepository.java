package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.NfseScheduleItemEntity;
import br.com.nfse.persistence.entity.NfseScheduleItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface NfseScheduleItemRepository extends JpaRepository<NfseScheduleItemEntity, UUID> {

    List<NfseScheduleItemEntity> findByScheduleId(UUID scheduleId);

    List<NfseScheduleItemEntity> findByStatusCiclo(NfseScheduleItemStatus status);

    @Query("SELECT i FROM NfseScheduleItemEntity i JOIN FETCH i.schedule s " +
           "WHERE s.ativo = true AND i.ativo = true AND i.statusCiclo = 'PENDENTE' " +
           "AND ((s.proximoEnvio <= :today AND i.tentativasCiclo = 0) " +
           "     OR (i.tentativasCiclo > 0 AND i.tentativasCiclo < s.maxTentativas))")
    List<NfseScheduleItemEntity> findItemsToSubmit(@Param("today") LocalDate today);

    @Modifying
    @Query("UPDATE NfseScheduleItemEntity i SET i.statusCiclo = 'PENDENTE', i.tentativasCiclo = 0, " +
           "i.nfseRequestId = null WHERE i.schedule.id = :scheduleId AND i.statusCiclo = 'SUCESSO'")
    void resetSucessoItemsForSchedule(@Param("scheduleId") UUID scheduleId);
}
