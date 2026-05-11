package br.com.nfse.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "nfse_schedule_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NfseScheduleItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private NfseScheduleEntity schedule;

    @Column(name = "prestador_cnpj", nullable = false, length = 14)
    private String prestadorCnpj;

    @Column(name = "prestador_razao_social", nullable = false, length = 150)
    private String prestadorRazaoSocial;

    @Column(name = "prestador_nome_fantasia", length = 150)
    private String prestadorNomeFantasia;

    @Column(name = "prestador_codigo_municipio", nullable = false, length = 9)
    private String prestadorCodigoMunicipio;

    @Column(name = "tomador_cnpj", length = 14)
    private String tomadorCnpj;

    @Column(name = "tomador_cpf", length = 11)
    private String tomadorCpf;

    @Column(name = "tomador_razao_social", nullable = false, length = 150)
    private String tomadorRazaoSocial;

    @Column(name = "tomador_email", nullable = false, length = 255)
    private String tomadorEmail;

    @Column(name = "servico_codigo", nullable = false, length = 9)
    private String servicoCodigo;

    @Column(name = "servico_discriminacao", nullable = false, columnDefinition = "TEXT")
    private String servicoDiscriminacao;

    @Column(name = "servico_valor", nullable = false, precision = 15, scale = 2)
    private BigDecimal servicoValor;

    @Column(name = "servico_aliquota", nullable = false, precision = 5, scale = 2)
    private BigDecimal servicoAliquota;

    @Column(name = "servico_codigo_municipio_incidencia", nullable = false, length = 9)
    private String servicoCodigoMunicipioIncidencia;

    @Column(name = "servico_cnae", length = 10)
    private String servicoCnae;

    @Column(nullable = false)
    @Builder.Default
    private boolean ativo = true;

    @Column(name = "status_ciclo", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private NfseScheduleItemStatus statusCiclo = NfseScheduleItemStatus.PENDENTE;

    @Column(name = "tentativas_ciclo", nullable = false)
    @Builder.Default
    private short tentativasCiclo = 0;

    @Column(name = "nfse_request_id")
    private UUID nfseRequestId;

    @Column(name = "external_ref", length = 100)
    private String externalRef;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = OffsetDateTime.now();
        updatedAt = createdAt;
        if (statusCiclo == null) statusCiclo = NfseScheduleItemStatus.PENDENTE;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
