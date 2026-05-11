package br.com.nfse.persistence.entity;

import br.com.nfse.core.enums.TipoIntegracao;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "municipio_config")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MunicipioConfigEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "codigo_ibge", nullable = false, unique = true, length = 9)
    private String codigoIbge;

    @Column(nullable = false)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_integracao", nullable = false, length = 30)
    private TipoIntegracao tipoIntegracao;

    @Column(name = "url_homologacao", length = 500)
    private String urlHomologacao;

    @Column(name = "url_producao", length = 500)
    private String urlProducao;

    @Column(nullable = false)
    private boolean ativo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = OffsetDateTime.now();
        updatedAt = createdAt;
        if (tipoIntegracao == null) tipoIntegracao = TipoIntegracao.PORTAL_NACIONAL;
        ativo = true;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
