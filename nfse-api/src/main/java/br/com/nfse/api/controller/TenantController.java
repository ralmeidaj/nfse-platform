package br.com.nfse.api.controller;

import br.com.nfse.core.dto.CertificateInfoDto;
import br.com.nfse.core.dto.CreateTenantRequest;
import br.com.nfse.core.dto.CreateTenantResponse;
import br.com.nfse.core.dto.NfseRequestDto;
import br.com.nfse.core.dto.TenantDto;
import br.com.nfse.core.dto.UpdateTenantRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import br.com.nfse.persistence.service.CertificateService;
import br.com.nfse.persistence.service.NfseRequestService;
import br.com.nfse.persistence.service.TenantService;

import java.time.OffsetDateTime;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/tenants")
@RequiredArgsConstructor
@Tag(name = "Tenants (Admin)", description = "Gerenciamento de tenants — uso interno")
public class TenantController {

    private final TenantService tenantService;
    private final CertificateService certificateService;
    private final NfseRequestService nfseRequestService;

    @GetMapping
    @Operation(summary = "Listar todos os tenants")
    public Page<TenantDto> listAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return tenantService.listAll(PageRequest.of(page, size, Sort.by("createdAt").descending()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastrar novo tenant", description = "Retorna o tenant e a rawApiKey — guarde-a pois não será exibida novamente")
    public CreateTenantResponse create(@Valid @RequestBody CreateTenantRequest request) {
        return tenantService.create(request);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar tenant por ID")
    public TenantDto findById(@PathVariable UUID id) {
        return tenantService.findById(id);
    }

    @PostMapping("/{id}/api-key")
    @Operation(summary = "Rotacionar API Key do tenant")
    public ResponseEntity<Map<String, String>> rotateApiKey(@PathVariable UUID id) {
        String newKey = tenantService.rotateApiKey(id);
        return ResponseEntity.ok(Map.of(
                "apiKey", newKey,
                "message", "Guarde esta chave — ela não será exibida novamente"
        ));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar dados do cliente")
    public TenantDto update(@PathVariable UUID id, @Valid @RequestBody UpdateTenantRequest request) {
        return tenantService.update(id, request);
    }

    @PutMapping("/{id}/webhook")
    @Operation(summary = "Registrar ou atualizar URL de webhook do tenant",
               description = "O secret gerado deve ser guardado para verificar a assinatura X-Nfse-Signature nas notificações")
    public ResponseEntity<Map<String, String>> updateWebhook(
            @PathVariable UUID id,
            @RequestBody UpdateWebhookRequest request) {
        TenantDto dto = tenantService.updateWebhook(id, request.url());
        String secret = tenantService.getWebhookSecret(id);
        return ResponseEntity.ok(Map.of(
                "webhookUrl", dto.webhookUrl(),
                "webhookSecret", secret,
                "message", "Guarde o secret — use-o para verificar X-Nfse-Signature nas notificações"
        ));
    }

    @GetMapping("/{id}/nfse")
    @Operation(summary = "Listar NFS-e de um tenant (visão admin)")
    public Page<NfseRequestDto> listNfse(
            @PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return nfseRequestService.listByTenant(id, startDate, endDate,
                PageRequest.of(page, size, Sort.by("createdAt").descending()));
    }

    @GetMapping("/{id}/certificate")
    @Operation(summary = "Consultar certificado ativo do tenant")
    public ResponseEntity<CertificateInfoDto> getCertificate(@PathVariable UUID id) {
        return certificateService.getCertificateInfo(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @PostMapping("/{id}/certificate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Upload de certificado digital A1 (.p12) do tenant")
    public void uploadCertificate(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam("password") String password) throws IOException {
        certificateService.uploadCertificate(id, file.getBytes(), password);
    }

    record UpdateWebhookRequest(@NotBlank String url) {}
}
