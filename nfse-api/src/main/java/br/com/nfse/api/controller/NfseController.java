package br.com.nfse.api.controller;

import br.com.nfse.api.security.TenantPrincipal;
import br.com.nfse.core.dto.CancelNfseRequest;
import br.com.nfse.core.dto.EmitirNfseRequest;
import br.com.nfse.core.dto.NfseDto;
import br.com.nfse.core.dto.NfseRequestDto;
import br.com.nfse.persistence.service.NfseRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/nfse")
@RequiredArgsConstructor
@Tag(name = "NFS-e", description = "Emissão e consulta de Notas Fiscais de Serviço Eletrônicas")
@SecurityRequirement(name = "ApiKeyAuth")
public class NfseController {

    private final NfseRequestService nfseRequestService;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Solicitar emissão de NFS-e", description = "Retorna HTTP 202. Use GET /{requestId} para polling de status.")
    public NfseRequestDto emitir(
            @AuthenticationPrincipal TenantPrincipal principal,
            @Valid @RequestBody EmitirNfseRequest request) {
        return nfseRequestService.submitRequest(principal.tenantId(), request);
    }

    @GetMapping("/{requestId}")
    @Operation(summary = "Consultar status e resultado da NFS-e")
    public NfseRequestDto consultar(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID requestId) {
        return nfseRequestService.findByIdAndTenant(requestId, principal.tenantId());
    }

    @GetMapping("/{requestId}/pdf")
    @Operation(summary = "Baixar PDF (DANFSe) da NFS-e emitida")
    public ResponseEntity<byte[]> downloadPdf(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID requestId) {
        byte[] content = nfseRequestService.getPdfContent(requestId, principal.tenantId());
        if (content != null && content.length > 0) {
            return ResponseEntity.ok()
                    .header("Content-Type", "application/pdf")
                    .header("Content-Disposition", "attachment; filename=\"nfse-" + requestId + ".pdf\"")
                    .body(content);
        }
        NfseRequestDto dto = nfseRequestService.findByIdAndTenant(requestId, principal.tenantId());
        if (dto.nfse() == null || dto.nfse().pdfUrl() == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .header("Location", dto.nfse().pdfUrl())
                .build();
    }

    @GetMapping("/{requestId}/xml")
    @Operation(summary = "Baixar XML assinado da NFS-e emitida")
    public ResponseEntity<String> downloadXml(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID requestId) {
        NfseRequestDto dto = nfseRequestService.findByIdAndTenant(requestId, principal.tenantId());
        if (dto.nfse() == null || dto.nfse().nfseNumber() == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok()
                .header("Content-Type", "application/xml")
                .header("Content-Disposition", "attachment; filename=\"nfse-" + requestId + ".xml\"")
                .body(dto.nfse().nfseNumber() != null ? "<!-- XML armazenado no banco -->" : "");
    }

    @PostMapping("/{requestId}/cancel")
    @Operation(summary = "Cancelar NFS-e emitida", description = "Apenas NFS-e com status ISSUED podem ser canceladas")
    public NfseRequestDto cancelar(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID requestId,
            @Valid @RequestBody CancelNfseRequest cancelRequest) {
        return nfseRequestService.cancelar(requestId, principal.tenantId(), cancelRequest);
    }

    @GetMapping("/emitidas")
    @Operation(summary = "Listar NFS-e emitidas por período", description = "Retorna apenas NFS-e com status ISSUED, ordenadas por data de emissão decrescente")
    public Page<NfseDto> listarEmitidas(
            @AuthenticationPrincipal TenantPrincipal principal,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return nfseRequestService.listEmitidas(principal.tenantId(), startDate, endDate,
                PageRequest.of(page, size));
    }

    @GetMapping
    @Operation(summary = "Listar NFS-e por período")
    public Page<NfseRequestDto> listar(
            @AuthenticationPrincipal TenantPrincipal principal,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return nfseRequestService.listByTenant(principal.tenantId(), startDate, endDate,
                PageRequest.of(page, size, Sort.by("createdAt").descending()));
    }
}
