package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.CancelNfseRequest;
import br.com.nfse.core.dto.EmitirNfseRequest;
import br.com.nfse.core.dto.NfseDto;
import br.com.nfse.core.dto.NfseRequestDto;
import br.com.nfse.core.enums.TipoIntegracao;
import br.com.nfse.core.exception.NfseException;
import br.com.nfse.core.exception.PdfUnavailableException;
import br.com.nfse.core.exception.ResourceNotFoundException;
import br.com.nfse.core.port.GovBrNfsePort;
import br.com.nfse.core.port.WebIssNfsePort;
import br.com.nfse.persistence.entity.MunicipioConfigEntity;
import br.com.nfse.persistence.entity.NfseEntity;
import br.com.nfse.persistence.entity.NfseRequestEntity;
import br.com.nfse.persistence.entity.NfseRequestStatus;
import br.com.nfse.persistence.entity.TenantEntity;
import br.com.nfse.persistence.repository.MunicipioConfigRepository;
import br.com.nfse.persistence.repository.NfseRepository;
import br.com.nfse.persistence.repository.NfseRequestRepository;
import br.com.nfse.persistence.repository.TenantRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NfseRequestService {

    private final NfseRequestRepository requestRepository;
    private final NfseRepository nfseRepository;
    private final TenantRepository tenantRepository;
    private final MunicipioConfigRepository municipioConfigRepository;
    private final NfseProcessor nfseProcessor;
    private final CertificateService certificateService;
    private final GovBrNfsePort govBrNfsePort;
    private final Optional<WebIssNfsePort> webIssNfsePort;
    private final ObjectMapper objectMapper;
    private final EmailService emailService;

    @Value("${nfse.govbr.ambiente:HOMOLOGACAO}")
    private String ambiente;

    @Transactional
    public NfseRequestDto submitRequest(UUID tenantId, EmitirNfseRequest request) {
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId.toString()));

        @SuppressWarnings("unchecked")
        Map<String, Object> payload = objectMapper.convertValue(request, Map.class);

        // Inject tenant's opSimpNac into prestador so the DPS builder uses the stored value
        @SuppressWarnings("unchecked")
        Map<String, Object> prestadorMap = (Map<String, Object>) payload.get("prestador");
        if (prestadorMap != null && tenant.getOpSimpNac() != null) {
            prestadorMap.put("opSimpNac", tenant.getOpSimpNac());
        }

        NfseRequestEntity entity = NfseRequestEntity.builder()
                .tenant(tenant)
                .externalRef(request.externalRef())
                .payload(payload)
                .status(NfseRequestStatus.PENDING)
                .build();
        requestRepository.save(entity);

        nfseProcessor.processAsync(entity.getId());

        return toDto(entity, null);
    }

    @Transactional
    public NfseRequestDto cancelar(UUID requestId, UUID tenantId, CancelNfseRequest cancelRequest) {
        NfseRequestEntity request = requestRepository.findByIdAndTenantId(requestId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("NfseRequest", requestId.toString()));

        if (request.getStatus() != NfseRequestStatus.ISSUED) {
            throw new NfseException("INVALID_STATUS_FOR_CANCEL",
                    "Apenas NFS-e com status ISSUED podem ser canceladas. Status atual: " + request.getStatus());
        }

        var nfse = nfseRepository.findByRequestId(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Nfse", requestId.toString()));

        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId.toString()));

        @SuppressWarnings("unchecked")
        String cnpjPrestador = (String) ((Map<String, Object>)
                request.getPayload().get("prestador")).get("cnpj");

        byte[] certContent = certificateService.getDecryptedCertificateContent(tenantId);
        String certPassword = certificateService.getDecryptedCertificatePassword(tenantId);

        MunicipioConfigEntity munConfig = tenant.getCodigoMunicipio() != null
                ? municipioConfigRepository.findByCodigoIbge(tenant.getCodigoMunicipio()).orElse(null)
                : null;
        TipoIntegracao tipo = munConfig != null ? munConfig.getTipoIntegracao() : TipoIntegracao.PORTAL_NACIONAL;

        String xmlEnviado;
        String rawResponse;

        if (tipo == TipoIntegracao.WEBISS) {
            WebIssNfsePort port = webIssNfsePort
                    .orElseThrow(() -> new IllegalStateException("WebISS client não disponível"));
            String wsUrl = "PRODUCAO".equalsIgnoreCase(ambiente)
                    ? munConfig.getUrlProducao() : munConfig.getUrlHomologacao();
            WebIssNfsePort.WebIssCancelamentoResult r = port.cancelar(
                    nfse.getNfseNumber(), cnpjPrestador,
                    tenant.getInscricaoMunicipal(), tenant.getCodigoMunicipio(),
                    certContent, certPassword, wsUrl);
            xmlEnviado = r.xmlEnviado();
            rawResponse = r.rawResponse();
        } else {
            GovBrNfsePort.NfseCancelamentoResult r = govBrNfsePort.cancelar(
                    nfse.getNfseNumber(), cnpjPrestador,
                    cancelRequest.motivo(), certContent, certPassword, ambiente);
            xmlEnviado = r.cancellationXmlSigned();
            rawResponse = r.govbrResponse();
        }

        OffsetDateTime now = OffsetDateTime.now();
        nfse.setCancelledAt(now);
        nfse.setCancellationMotivo(cancelRequest.motivo());
        nfse.setCancellationXmlSigned(xmlEnviado);
        nfse.setGovbrCancellationResponse(rawResponse);
        nfseRepository.save(nfse);

        request.setStatus(NfseRequestStatus.CANCELLED);
        requestRepository.save(request);

        emailService.sendNfseCancelled(request.getTenant().getEmail(), nfse.getNfseNumber(), requestId);

        return toDto(request, toNfseDto(nfse));
    }

    @Transactional(readOnly = true)
    public NfseRequestDto findById(UUID requestId) {
        NfseRequestEntity entity = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("NfseRequest", requestId.toString()));
        NfseDto nfseDto = nfseRepository.findByRequestId(requestId)
                .map(this::toNfseDto)
                .orElse(null);
        return toDto(entity, nfseDto);
    }

    @Transactional(readOnly = true)
    public NfseRequestDto findByIdAndTenant(UUID requestId, UUID tenantId) {
        NfseRequestEntity entity = requestRepository.findByIdAndTenantId(requestId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("NfseRequest", requestId.toString()));
        NfseDto nfseDto = nfseRepository.findByRequestId(requestId)
                .map(this::toNfseDto)
                .orElse(null);
        return toDto(entity, nfseDto);
    }

    @Transactional(readOnly = true)
    public Page<NfseRequestDto> listByTenant(UUID tenantId, OffsetDateTime start, OffsetDateTime end, Pageable pageable) {
        return requestRepository.findByTenantIdAndCreatedAtBetween(tenantId, start, end, pageable)
                .map(e -> toDto(e, null));
    }

    @Transactional(readOnly = true)
    public Page<NfseDto> listEmitidas(UUID tenantId, OffsetDateTime start, OffsetDateTime end, Pageable pageable) {
        return nfseRepository.findByTenantIdAndIssuedAtBetweenOrderByIssuedAtDesc(tenantId, start, end, pageable)
                .map(this::toNfseDto);
    }

    @Transactional
    public byte[] getPdfContent(UUID requestId, UUID tenantId) {
        requestRepository.findByIdAndTenantId(requestId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("NfseRequest", requestId.toString()));

        NfseEntity nfse = nfseRepository.findByRequestId(requestId).orElse(null);
        if (nfse == null) return null;

        if (nfse.getPdfContent() != null && nfse.getPdfContent().length > 0) {
            return nfse.getPdfContent();
        }

        if (nfse.getPdfUrl() == null || nfse.getPdfUrl().isBlank()) {
            return null;
        }

        try {
            byte[] certContent = certificateService.getDecryptedCertificateContent(tenantId);
            String certPassword = certificateService.getDecryptedCertificatePassword(tenantId);
            byte[] pdf = govBrNfsePort.downloadPdf(nfse.getPdfUrl(), certContent, certPassword);
            if (pdf != null && pdf.length > 0) {
                nfse.setPdfContent(pdf);
                nfseRepository.save(nfse);
                return pdf;
            }
        } catch (Exception e) {
            throw new PdfUnavailableException();
        }

        return null;
    }

    private NfseDto toNfseDto(NfseEntity n) {
        return new NfseDto(
                n.getId(),
                n.getNfseNumber(),
                n.getVerificationCode(),
                n.getPdfUrl(),
                n.getAmbiente(),
                n.getIssuedAt(),
                n.getGovbrEmissionResponse(),
                n.getCancelledAt(),
                n.getCancellationMotivo(),
                n.getCancellationXmlSigned(),
                n.getGovbrCancellationResponse()
        );
    }

    private NfseRequestDto toDto(NfseRequestEntity e, NfseDto nfseDto) {
        return new NfseRequestDto(
                e.getId(),
                e.getStatus().name(),
                e.getExternalRef(),
                nfseDto,
                e.getErrorDetail(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
