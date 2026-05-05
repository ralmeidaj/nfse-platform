package br.com.nfse.persistence.service;

import br.com.nfse.persistence.entity.NfseEntity;
import br.com.nfse.persistence.entity.NfseRequestEntity;
import br.com.nfse.persistence.entity.TenantEntity;
import br.com.nfse.persistence.entity.WebhookLogEntity;
import br.com.nfse.persistence.repository.TenantRepository;
import br.com.nfse.persistence.repository.WebhookLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebhookService {

    private static final String EVENT_NFS_E_ISSUED    = "NFS_E_ISSUED";
    private static final String EVENT_NFS_E_ERROR     = "NFS_E_ERROR";
    private static final String STATUS_DELIVERED      = "DELIVERED";
    private static final String STATUS_FAILED         = "FAILED";

    private final WebhookLogRepository webhookLogRepository;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Transactional
    public void notifyError(NfseRequestEntity request, String errorDetail) {
        TenantEntity tenant = tenantRepository.findById(request.getTenant().getId()).orElse(null);
        if (tenant == null || tenant.getWebhookUrl() == null || tenant.getWebhookUrl().isBlank()) return;

        String payload = buildErrorPayload(request, errorDetail);

        WebhookLogEntity entry = WebhookLogEntity.builder()
                .tenant(tenant)
                .nfseRequest(request)
                .event(EVENT_NFS_E_ERROR)
                .payload(payload)
                .status("PENDING")
                .attemptCount(0)
                .build();
        webhookLogRepository.save(entry);

        attemptDelivery(entry, tenant.getWebhookUrl(), tenant.getWebhookSecret());
        webhookLogRepository.save(entry);
    }

    @Transactional
    public void notifyIssued(NfseRequestEntity request, NfseEntity nfse) {
        TenantEntity tenant = tenantRepository.findById(request.getTenant().getId()).orElse(null);
        if (tenant == null || tenant.getWebhookUrl() == null || tenant.getWebhookUrl().isBlank()) return;

        String payload = buildPayload(request, nfse);

        WebhookLogEntity log = WebhookLogEntity.builder()
                .tenant(tenant)
                .nfseRequest(request)
                .event(EVENT_NFS_E_ISSUED)
                .payload(payload)
                .status("PENDING")
                .attemptCount(0)
                .build();
        webhookLogRepository.save(log);

        attemptDelivery(log, tenant.getWebhookUrl(), tenant.getWebhookSecret());
        webhookLogRepository.save(log);
    }

    @Scheduled(fixedDelayString = "${nfse.webhook.retry-delay-ms:120000}")
    @Transactional
    public void retryFailed() {
        var retryable = webhookLogRepository.findRetryable(PageRequest.of(0, 20));
        if (retryable.isEmpty()) return;
        log.info("Retentando entrega de {} webhook(s)", retryable.size());
        for (WebhookLogEntity entry : retryable) {
            String webhookUrl = entry.getTenant().getWebhookUrl();
            String secret     = entry.getTenant().getWebhookSecret();
            if (webhookUrl == null || webhookUrl.isBlank()) {
                entry.setStatus(STATUS_FAILED);
                entry.setErrorMessage("Webhook URL removida do tenant");
                continue;
            }
            attemptDelivery(entry, webhookUrl, secret);
            webhookLogRepository.save(entry);
        }
    }

    private void attemptDelivery(WebhookLogEntity entry, String webhookUrl, String secret) {
        entry.setAttemptCount(entry.getAttemptCount() + 1);
        entry.setLastAttemptAt(OffsetDateTime.now());
        try {
            String signature = sign(entry.getPayload(), secret);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("X-Nfse-Event", entry.getEvent())
                    .header("X-Nfse-Delivery-Id", entry.getId().toString())
                    .header("X-Nfse-Signature", "sha256=" + signature)
                    .POST(HttpRequest.BodyPublishers.ofString(entry.getPayload(), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            entry.setResponseStatus(response.statusCode());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                entry.setStatus(STATUS_DELIVERED);
                log.info("Webhook entregue: deliveryId={} status={}", entry.getId(), response.statusCode());
            } else {
                entry.setStatus(STATUS_FAILED);
                entry.setErrorMessage("HTTP " + response.statusCode() + ": " + truncate(response.body()));
                log.warn("Webhook rejeitado: deliveryId={} status={}", entry.getId(), response.statusCode());
            }
        } catch (Exception e) {
            entry.setStatus(STATUS_FAILED);
            entry.setErrorMessage(truncate(e.getMessage()));
            log.warn("Webhook falhou: deliveryId={} motivo={}", entry.getId(), e.getMessage());
        }
    }

    private String buildErrorPayload(NfseRequestEntity request, String errorDetail) {
        try {
            Map<String, Object> payload = Map.of(
                    "event",       EVENT_NFS_E_ERROR,
                    "requestId",   request.getId().toString(),
                    "externalRef", request.getExternalRef() != null ? request.getExternalRef() : "",
                    "errorDetail", errorDetail != null ? errorDetail : ""
            );
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao serializar payload de erro do webhook", e);
        }
    }

    private String buildPayload(NfseRequestEntity request, NfseEntity nfse) {
        try {
            Map<String, Object> payload = Map.of(
                    "event",             EVENT_NFS_E_ISSUED,
                    "requestId",         request.getId().toString(),
                    "externalRef",       request.getExternalRef() != null ? request.getExternalRef() : "",
                    "nfseNumber",        nfse.getNfseNumber() != null ? nfse.getNfseNumber() : "",
                    "verificationCode",  nfse.getVerificationCode() != null ? nfse.getVerificationCode() : "",
                    "pdfUrl",            nfse.getPdfUrl() != null ? nfse.getPdfUrl() : "",
                    "ambiente",          nfse.getAmbiente(),
                    "issuedAt",          nfse.getIssuedAt().toString()
            );
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao serializar payload do webhook", e);
        }
    }

    private String sign(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao assinar payload do webhook", e);
        }
    }

    private String truncate(String text) {
        if (text == null) return "";
        return text.length() > 500 ? text.substring(0, 500) : text;
    }
}
