package br.com.nfse.persistence.service;

import br.com.nfse.core.port.GovBrNfsePort;
import br.com.nfse.core.port.GovBrNfsePort.NfseEmissaoResult;
import br.com.nfse.persistence.entity.NfseEntity;
import br.com.nfse.persistence.entity.NfseRequestEntity;
import br.com.nfse.persistence.entity.NfseRequestStatus;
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
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class NfseProcessor {

    private final NfseRequestRepository requestRepository;
    private final NfseRepository nfseRepository;
    private final TenantRepository tenantRepository;
    private final CertificateService certificateService;
    private final GovBrNfsePort govBrNfsePort;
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

    @Scheduled(fixedDelayString = "${nfse.processor.pdf-retry-delay-ms:300000}")
    @Transactional
    public void retryPendingPdfDownloads() {
        List<NfseEntity> pendingPdfs = nfseRepository.findWithPendingPdfDownload(PageRequest.of(0, 20));
        if (pendingPdfs.isEmpty()) return;
        log.info("Retentando download de PDF para {} NFS-e(s)", pendingPdfs.size());
        for (NfseEntity nfse : pendingPdfs) {
            try {
                UUID tenantId = nfse.getTenant().getId();
                byte[] certContent = certificateService.getDecryptedCertificateContent(tenantId);
                String certPassword = certificateService.getDecryptedCertificatePassword(tenantId);
                byte[] pdf = govBrNfsePort.downloadPdf(nfse.getPdfUrl(), certContent, certPassword);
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
        NfseRequestEntity request = requestRepository.findById(requestId).orElse(null);
        if (request == null || request.getStatus() != NfseRequestStatus.PENDING) {
            return;
        }

        request.setStatus(NfseRequestStatus.PROCESSING);
        request.setAttemptCount((short) (request.getAttemptCount() + 1));
        requestRepository.save(request);

        UUID tenantId = request.getTenant().getId();
        String tenantEmail = tenantRepository.findById(tenantId)
                .map(t -> t.getEmail()).orElse(null);

        try {
            byte[] certContent = certificateService.getDecryptedCertificateContent(tenantId);
            String certPassword = certificateService.getDecryptedCertificatePassword(tenantId);

            NfseEmissaoResult result = govBrNfsePort.emitir(request.getPayload(), certContent, certPassword, ambiente);

            if (result.isAsync()) {
                request.setGovbrProtocol(result.protocolNumber());
                request.setGovbrXmlSigned(result.xmlSigned());
                requestRepository.save(request);
                log.info("NFS-e enviada ao gov.br em modo assíncrono: requestId={} protocolo={}",
                        requestId, result.protocolNumber());
                return;
            }

            issueFromResult(request, result, certContent, certPassword);

        } catch (Exception e) {
            log.error("Erro ao emitir NFS-e: requestId={}", requestId, e);
            request.setStatus(NfseRequestStatus.ERROR);
            request.setErrorDetail(e.getMessage());
            requestRepository.save(request);
            webhookService.notifyError(request, e.getMessage());
            emailService.sendNfseError(tenantEmail, e.getMessage(), requestId);
        }
    }

    @Transactional
    public void issueFromResult(NfseRequestEntity request, NfseEmissaoResult result,
                                byte[] certContent, String certPassword) {
        String xmlSigned = result.xmlSigned() != null
                ? result.xmlSigned()
                : request.getGovbrXmlSigned();

        byte[] pdfContent = downloadPdfSafely(result.pdfUrl(), certContent, certPassword);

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

        log.info("NFS-e emitida: requestId={} nfseNumber={} pdfArmazenado={}",
                request.getId(), result.nfseNumber(), pdfContent != null);

        webhookService.notifyIssued(request, nfse);
        String email = tenantRepository.findById(request.getTenant().getId())
                .map(t -> t.getEmail()).orElse(null);
        emailService.sendNfseIssued(email, result.nfseNumber(), request.getId());
    }

    private byte[] downloadPdfSafely(String pdfUrl, byte[] certContent, String certPassword) {
        if (pdfUrl == null || pdfUrl.isBlank()) {
            return null;
        }
        try {
            return govBrNfsePort.downloadPdf(pdfUrl, certContent, certPassword);
        } catch (Exception e) {
            log.warn("Não foi possível baixar o PDF da NFS-e (url={}): {}", pdfUrl, e.getMessage());
            return null;
        }
    }
}
