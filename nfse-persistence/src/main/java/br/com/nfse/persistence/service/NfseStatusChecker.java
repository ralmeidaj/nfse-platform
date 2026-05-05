package br.com.nfse.persistence.service;

import br.com.nfse.core.port.GovBrNfsePort;
import br.com.nfse.core.port.GovBrNfsePort.NfseEmissaoResult;
import br.com.nfse.persistence.entity.NfseRequestEntity;
import br.com.nfse.persistence.entity.NfseRequestStatus;
import br.com.nfse.persistence.repository.NfseRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NfseStatusChecker {

    private final NfseRequestRepository requestRepository;
    private final CertificateService certificateService;
    private final GovBrNfsePort govBrNfsePort;
    private final NfseProcessor nfseProcessor;
    private final WebhookService webhookService;

    @Value("${nfse.govbr.ambiente:HOMOLOGACAO}")
    private String ambiente;

    @Value("${nfse.processor.status-check-max-attempts:10}")
    private int maxAttempts;

    @Scheduled(fixedDelayString = "${nfse.processor.status-check-delay-ms:300000}")
    @Transactional
    public void checkPendingAtGovBr() {
        List<NfseRequestEntity> processing =
                requestRepository.findProcessingWithProtocol(PageRequest.of(0, 20));

        if (processing.isEmpty()) return;

        log.info("Verificando {} NFS-e(s) em processamento no gov.br", processing.size());

        for (NfseRequestEntity request : processing) {
            try {
                byte[] certContent  = certificateService.getDecryptedCertificateContent(request.getTenant().getId());
                String certPassword = certificateService.getDecryptedCertificatePassword(request.getTenant().getId());

                Optional<NfseEmissaoResult> result = govBrNfsePort.consultarLote(
                        request.getGovbrProtocol(), certContent, certPassword, ambiente);

                if (result.isEmpty()) {
                    log.debug("NFS-e ainda em processamento no gov.br: requestId={} protocolo={}",
                            request.getId(), request.getGovbrProtocol());

                    if (request.getAttemptCount() >= maxAttempts) {
                        log.warn("Máximo de tentativas atingido: requestId={}", request.getId());
                        request.setStatus(NfseRequestStatus.ERROR);
                        request.setErrorDetail("Timeout: gov.br não processou após " + maxAttempts + " verificações");
                        requestRepository.save(request);
                        webhookService.notifyError(request, request.getErrorDetail());
                    } else {
                        request.setAttemptCount((short) (request.getAttemptCount() + 1));
                        requestRepository.save(request);
                    }
                    continue;
                }

                nfseProcessor.issueFromResult(request, result.get(), certContent, certPassword);

            } catch (Exception e) {
                log.error("Erro ao verificar status no gov.br: requestId={} protocolo={}",
                        request.getId(), request.getGovbrProtocol(), e);
                request.setStatus(NfseRequestStatus.ERROR);
                request.setErrorDetail(e.getMessage());
                requestRepository.save(request);
                webhookService.notifyError(request, e.getMessage());
            }
        }
    }
}
