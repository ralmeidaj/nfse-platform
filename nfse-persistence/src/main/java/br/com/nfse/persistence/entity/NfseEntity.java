package br.com.nfse.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "nfses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NfseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private TenantEntity tenant;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, unique = true)
    private NfseRequestEntity request;

    @Column(name = "nfse_number", length = 50)
    private String nfseNumber;

    @Column(name = "verification_code", length = 100)
    private String verificationCode;

    @Column(name = "xml_signed", columnDefinition = "TEXT")
    private String xmlSigned;

    @Column(name = "pdf_url")
    private String pdfUrl;

    @Column(name = "ambiente", nullable = false, length = 20)
    private String ambiente;

    @Column(name = "issued_at")
    private OffsetDateTime issuedAt;

    @Column(name = "pdf_content")
    private byte[] pdfContent;

    @Column(name = "govbr_emission_response", columnDefinition = "TEXT")
    private String govbrEmissionResponse;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "cancellation_motivo", columnDefinition = "TEXT")
    private String cancellationMotivo;

    @Column(name = "cancellation_xml_signed", columnDefinition = "TEXT")
    private String cancellationXmlSigned;

    @Column(name = "govbr_cancellation_response", columnDefinition = "TEXT")
    private String govbrCancellationResponse;
}
