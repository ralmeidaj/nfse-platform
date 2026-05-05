package br.com.nfse.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "nfse_schedule_execucoes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NfseScheduleExecucaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private NfseScheduleEntity schedule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private NfseScheduleItemEntity item;

    @Column(name = "executado_em", nullable = false)
    private OffsetDateTime executadoEm;

    @Column(nullable = false)
    private short tentativa;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "nfse_request_id")
    private UUID nfseRequestId;

    @Column(name = "erro_detalhe", columnDefinition = "TEXT")
    private String erroDetalhe;

    @PrePersist
    void prePersist() {
        if (executadoEm == null) executadoEm = OffsetDateTime.now();
    }
}
