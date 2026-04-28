package br.com.nfse.persistence.repository;

import br.com.nfse.persistence.entity.WebhookLogEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface WebhookLogRepository extends JpaRepository<WebhookLogEntity, UUID> {

    @Query("SELECT w FROM WebhookLogEntity w WHERE w.status IN ('PENDING', 'FAILED') AND w.attemptCount < 3")
    List<WebhookLogEntity> findRetryable(Pageable pageable);
}
