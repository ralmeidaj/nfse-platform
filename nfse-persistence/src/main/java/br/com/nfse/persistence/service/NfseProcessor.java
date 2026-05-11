package br.com.nfse.persistence.service;

import br.com.nfse.core.enums.TipoIntegracao;
import br.com.nfse.core.port.GovBrNfsePort;
import br.com.nfse.core.port.GovBrNfsePort.NfseEmissaoResult;
import br.com.nfse.core.port.SalvadorNfsePort;
import br.com.nfse.core.port.SaoPauloNfsePort;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class NfseProcessor {

    private final NfseRequestRepository requestRepository;
    private final NfseRepository nfseRepository;
    private final TenantRepository tenantRepository;
    private final MunicipioConfigRepository municipioConfigRepository;
    private final CertificateService certificateService;
    private final GovBrNfsePort govBrNfsePort;
    private final Optional<WebIssNfsePort> webIssNfsePort;
    private final Optional<SalvadorNfsePort> salvadorNfsePort;
    private final Optional<SaoPauloNfsePort> saoPauloNfsePort;
    private final WebhookService webhookService;
    private final EmailService emailService;

    @Value("${nfse.govbr.ambiente:HOMOLOGACAO}")
    private String ambiente;

    @Async("nfseTaskExecutor")
    public void processAsync(UUID requestId) {
        processSingle(requestId);
    }

    @Scheduled(fixedDelayString = "${nfse.processor.retry-delay-ms:60000}")
    public void retryPending() {
        List<NfseRequestEntity> pending = requestRepository.findPendingForProcessing(PageRequest.of(0, 10));
        pending.forEach(r -> processSingle(r.getId()));
    }

    @Scheduled(fixedDelayString = "${nfse.processor.municipal-poll-delay-ms:30000}")
    @Transactional
    public void pollMunicipalProtocols() {
        List<NfseRequestEntity> processing =
                requestRepository.findProcessingWithProtocol(PageRequest.of(0, 20));

        for (NfseRequestEntity request : processing) {
            UUID tid = Objects.requireNonNull(request.getTenant().getId(), "tenantId");
            TenantEntity tenant = tenantRepository.findById(tid).orElse(null);
            if (tenant == null) continue;

            MunicipioConfigEntity munConfig = resolveMunicipioConfig(tenant);
            TipoIntegracao tipo = munConfig != null ? munConfig.getTipoIntegracao() : TipoIntegracao.PORTAL_NACIONAL;

            if (tipo != TipoIntegracao.ABRASF_MUNICIPAL && tipo != TipoIntegracao.SAO_PAULO) continue;

            try {
                byte[] cert     = certificateService.getDecryptedCertificateContent(tid);
                String certPass = certificateService.getDecryptedCertificatePassword(tid);
                String wsBase   = resolveWsBaseUrl(munConfig);
                long rpsNumero  = deriveRpsNumero(request.getId());
                String protocolo = request.getGovbrProtocol();

                Optional<NfseEmissaoResult> result = tipo == TipoIntegracao.ABRASF_MUNICIPAL
                        ? consultarSalvador(protocolo, rpsNumero, tenant, cert, certPass, wsBase)
                        : consultarSaoPaulo(protocolo, rpsNumero, tenant, cert, certPass, wsBase);

                result.ifPresent(r -> issueFromResult(request, r, cert, certPass));

            } catch (Exception e) {
                log.error("Erro ao consultar protocolo municipal [{}]: requestId={} protocolo={}",
                        tipo, request.getId(), request.getGovbrProtocol(), e);
                request.setStatus(NfseRequestStatus.ERROR);
                request.setErrorDetail(e.getMessage());
                requestRepository.save(request);
                webhookService.notifyError(request, e.getMessage());
            }
        }
    }

    @Scheduled(fixedDelayString = "${nfse.processor.pdf-retry-delay-ms:300000}")
    @Transactional
    public void retryPendingPdfDownloads() {
        List<NfseEntity> pendingPdfs = nfseRepository.findWithPendingPdfDownload(PageRequest.of(0, 20));
        if (pendingPdfs.isEmpty()) return;
        log.info("Retentando download de PDF para {} NFS-e(s)", pendingPdfs.size());
        for (NfseEntity nfse : pendingPdfs) {
            try {
                UUID tenantId   = nfse.getTenant().getId();
                byte[] cert     = certificateService.getDecryptedCertificateContent(tenantId);
                String certPass = certificateService.getDecryptedCertificatePassword(tenantId);
                byte[] pdf      = govBrNfsePort.downloadPdf(nfse.getPdfUrl(), cert, certPass);
                if (pdf != null && pdf.length > 0) {
                    nfse.setPdfContent(pdf);
                    nfseRepository.save(nfse);
                    log.info("PDF armazenado via retry: nfseId={} bytes={}", nfse.getId(), pdf.length);
                }
            } catch (Exception e) {
                log.warn("Retry PDF falhou: nfseId={} motivo={}", nfse.getId(), e.getMessage());
            }
        }
    }

    @Transactional
    public void processSingle(UUID requestId) {
        NfseRequestEntity request = requestRepository.findById(Objects.requireNonNull(requestId)).orElse(null);
        if (request == null || request.getStatus() != NfseRequestStatus.PENDING) return;

        request.setStatus(NfseRequestStatus.PROCESSING);
        request.setAttemptCount((short) (request.getAttemptCount() + 1));
        requestRepository.save(request);

        UUID tenantId   = Objects.requireNonNull(request.getTenant().getId(), "tenantId");
        TenantEntity tenant = tenantRepository.findById(tenantId).orElseThrow();
        String tenantEmail  = tenant.getEmail();

        try {
            byte[] cert     = certificateService.getDecryptedCertificateContent(tenantId);
            String certPass = certificateService.getDecryptedCertificatePassword(tenantId);
            Map<String, Object> payload = enrichPayload(request.getPayload(), tenant);

            MunicipioConfigEntity munConfig = resolveMunicipioConfig(tenant);
            TipoIntegracao tipo = munConfig != null ? munConfig.getTipoIntegracao() : TipoIntegracao.PORTAL_NACIONAL;

            switch (tipo) {
                case WEBISS -> {
                    NfseEmissaoResult result = emitirWebIss(request, tenant, munConfig, payload, cert, certPass);
                    issueFromResult(request, result, cert, certPass);
                }
                case ABRASF_MUNICIPAL -> {
                    SalvadorNfsePort sal = salvadorNfsePort.orElseThrow(() -> noClient("Salvador"));
                    emitirMunicipalAsync(request, tenant, munConfig, payload, cert, certPass,
                            sal::emitirLote, "Salvador");
                }
                case SAO_PAULO -> {
                    SaoPauloNfsePort sp = saoPauloNfsePort.orElseThrow(() -> noClient("São Paulo"));
                    emitirMunicipalAsync(request, tenant, munConfig, payload, cert, certPass,
                            sp::emitirLote, "São Paulo");
                }
                default -> {
                    NfseEmissaoResult result = govBrNfsePort.emitir(payload, cert, certPass, ambiente);
                    if (result.isAsync()) {
                        request.setGovbrProtocol(result.protocolNumber());
                        request.setGovbrXmlSigned(result.xmlSigned());
                        requestRepository.save(request);
                        log.info("NFS-e enviada ao gov.br assincronamente: requestId={} protocolo={}",
                                requestId, result.protocolNumber());
                        return;
                    }
                    issueFromResult(request, result, cert, certPass);
                }
            }

        } catch (Exception e) {
            log.error("Erro ao emitir NFS-e: requestId={}", requestId, e);
            request.setStatus(NfseRequestStatus.ERROR);
            request.setErrorDetail(e.getMessage());
            requestRepository.save(request);
            webhookService.notifyError(request, e.getMessage());
            emailService.sendNfseError(tenantEmail, e.getMessage(), requestId);
        }
    }

    // ── emissão ──────────────────────────────────────────────────────────────

    private NfseEmissaoResult emitirWebIss(NfseRequestEntity request, TenantEntity tenant,
                                           MunicipioConfigEntity munConfig,
                                           Map<String, Object> payload,
                                           byte[] cert, String certPass) {
        WebIssNfsePort port = webIssNfsePort.orElseThrow(() -> noClient("WebISS"));
        String wsUrl = requireWsUrl(munConfig);
        long rpsNumero = deriveRpsNumero(request.getId());
        log.info("Emitindo NFS-e via WebISS: tenantId={} rpsNumero={}", tenant.getId(), rpsNumero);
        WebIssNfsePort.WebIssEmissaoResult r = port.emitir(payload, rpsNumero, cert, certPass, wsUrl);
        return NfseEmissaoResult.sync(r.nfseNumber(), r.codigoVerificacao(), r.xmlEnviado(), null, r.rawResponse());
    }

    private interface LoteEmissor {
        String emitirLote(Map<String, Object> payload, long rpsNumero,
                          byte[] cert, String certPass, String wsBase);
    }

    private void emitirMunicipalAsync(NfseRequestEntity request, TenantEntity tenant,
                                      MunicipioConfigEntity munConfig,
                                      Map<String, Object> payload,
                                      byte[] cert, String certPass,
                                      LoteEmissor emissor, String nome) {
        String wsBase  = requireWsUrl(munConfig);
        long rpsNumero = deriveRpsNumero(request.getId());
        log.info("Emitindo NFS-e via {}: tenantId={} rpsNumero={}", nome, tenant.getId(), rpsNumero);
        String protocolo = emissor.emitirLote(payload, rpsNumero, cert, certPass, wsBase);
        request.setGovbrProtocol(protocolo);
        requestRepository.save(request);
        log.info("Lote enviado ao {}: requestId={} protocolo={}", nome, request.getId(), protocolo);
    }

    // ── polling ──────────────────────────────────────────────────────────────

    private Optional<NfseEmissaoResult> consultarSalvador(String protocolo, long rpsNumero,
                                                           TenantEntity tenant,
                                                           byte[] cert, String certPass, String wsBase) {
        return salvadorNfsePort.orElseThrow(() -> noClient("Salvador"))
                .consultarNfse(protocolo, rpsNumero, tenant.getCnpj(), tenant.getInscricaoMunicipal(),
                        cert, certPass, wsBase)
                .map(r -> NfseEmissaoResult.sync(r.nfseNumber(), r.codigoVerificacao(), null, null, r.rawResponse()));
    }

    private Optional<NfseEmissaoResult> consultarSaoPaulo(String protocolo, long rpsNumero,
                                                           TenantEntity tenant,
                                                           byte[] cert, String certPass, String wsBase) {
        return saoPauloNfsePort.orElseThrow(() -> noClient("São Paulo"))
                .consultarNfse(protocolo, rpsNumero, tenant.getCnpj(), tenant.getInscricaoMunicipal(),
                        cert, certPass, wsBase)
                .map(r -> NfseEmissaoResult.sync(r.nfseNumber(), r.codigoVerificacao(), null, null, r.rawResponse()));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    @Transactional
    public void issueFromResult(NfseRequestEntity request, NfseEmissaoResult result,
                                byte[] cert, String certPass) {
        String xmlSigned  = result.xmlSigned() != null ? result.xmlSigned() : request.getGovbrXmlSigned();
        byte[] pdfContent = downloadPdfSafely(result.pdfUrl(), cert, certPass);

        NfseEntity nfse = NfseEntity.builder()
                .tenant(request.getTenant())
                .request(request)
                .nfseNumber(result.nfseNumber())
                .verificationCode(result.verificationCode())
                .xmlSigned(xmlSigned)
                .pdfUrl(result.pdfUrl())
                .pdfContent(pdfContent)
                .ambiente(ambiente)
                .issuedAt(OffsetDateTime.now())
                .govbrEmissionResponse(result.govbrResponse())
                .build();
        nfseRepository.save(nfse);

        request.setStatus(NfseRequestStatus.ISSUED);
        requestRepository.save(request);
        log.info("NFS-e emitida: requestId={} nfseNumber={}", request.getId(), result.nfseNumber());

        webhookService.notifyIssued(request, nfse);
        UUID tid = Objects.requireNonNull(request.getTenant().getId(), "tenantId");
        tenantRepository.findById(tid)
                .map(TenantEntity::getEmail)
                .ifPresent(email -> emailService.sendNfseIssued(email, result.nfseNumber(), request.getId()));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> enrichPayload(Map<String, Object> original, TenantEntity tenant) {
        Map<String, Object> payload   = new HashMap<>(original);
        Map<String, Object> prestador = new HashMap<>((Map<String, Object>) payload.get("prestador"));
        String opSimpNac  = tenant.getOpSimpNac() != null ? tenant.getOpSimpNac() : "1";
        String regEspTrib = "3".equals(opSimpNac) ? "1" : "0";
        prestador.put("opSimpNac",  opSimpNac);
        prestador.put("regEspTrib", regEspTrib);
        if (tenant.getInscricaoMunicipal() != null && !tenant.getInscricaoMunicipal().isBlank()) {
            prestador.put("inscricaoMunicipal", tenant.getInscricaoMunicipal());
        }
        payload.put("prestador", prestador);
        return payload;
    }

    private byte[] downloadPdfSafely(String pdfUrl, byte[] cert, String certPass) {
        if (pdfUrl == null || pdfUrl.isBlank()) return null;
        try {
            return govBrNfsePort.downloadPdf(pdfUrl, cert, certPass);
        } catch (Exception e) {
            log.warn("Não foi possível baixar o PDF (url={}): {}", pdfUrl, e.getMessage());
            return null;
        }
    }

    private MunicipioConfigEntity resolveMunicipioConfig(TenantEntity tenant) {
        String codigo = tenant.getCodigoMunicipio();
        if (codigo == null || codigo.isBlank()) return null;
        return municipioConfigRepository.findByCodigoIbge(codigo).orElse(null);
    }

    private String resolveWsBaseUrl(MunicipioConfigEntity munConfig) {
        if (munConfig == null) return null;
        return "PRODUCAO".equalsIgnoreCase(ambiente)
                ? munConfig.getUrlProducao()
                : munConfig.getUrlHomologacao();
    }

    private String requireWsUrl(MunicipioConfigEntity munConfig) {
        String url = resolveWsBaseUrl(munConfig);
        if (url == null || url.isBlank()) {
            throw new IllegalStateException(
                    "URL do município não configurada. Configure em Admin > Municípios. ambiente=" + ambiente);
        }
        return url;
    }

    private long deriveRpsNumero(UUID requestId) {
        return (requestId.getLeastSignificantBits() & 0x7FFF_FFFFL) % 999_999_998L + 1;
    }

    private static IllegalStateException noClient(String nome) {
        return new IllegalStateException(nome + " client não disponível no classpath");
    }
}
