package br.com.nfse.persistence.entity;

import br.com.nfse.core.enums.TipoIntegracao;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tenants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true, length = 14)
    private String cnpj;

    @Column(name = "api_key_hash", nullable = false, unique = true, length = 64)
    private String apiKeyHash;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private TenantStatus status;

    @Column(nullable = false, length = 50)
    private String plan;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "webhook_url")
    private String webhookUrl;

    @Column(name = "webhook_secret", length = 64)
    private String webhookSecret;

    @Column(name = "nome_fantasia")
    private String nomeFantasia;

    @Column(name = "username", unique = true, length = 100)
    private String username;

    @Column(name = "password_hash", length = 60)
    private String passwordHash;

    @Column(name = "email")
    private String email;

    @Column(name = "codigo_municipio", length = 9)
    private String codigoMunicipio;

    @Column(name = "op_simples_nacional", length = 1)
    private String opSimpNac;

    @Column(name = "tipo_integracao", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    private TipoIntegracao tipoIntegracao;

    @Column(name = "inscricao_municipal", length = 20)
    private String inscricaoMunicipal;

    @Column(name = "webiss_url_homologacao", length = 255)
    private String webissUrlHomologacao;

    @Column(name = "webiss_url_producao", length = 255)
    private String webissUrlProducao;

    @PrePersist
    void prePersist() {
        createdAt = OffsetDateTime.now();
        updatedAt = createdAt;
        if (status == null) status = TenantStatus.ACTIVE;
        if (plan == null) plan = "BASIC";
        if (tipoIntegracao == null) tipoIntegracao = TipoIntegracao.PORTAL_NACIONAL;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
