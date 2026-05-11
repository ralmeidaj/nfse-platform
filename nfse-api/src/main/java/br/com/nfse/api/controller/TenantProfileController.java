package br.com.nfse.api.controller;

import br.com.nfse.api.security.TenantPrincipal;
import br.com.nfse.core.dto.CertificateInfoDto;
import br.com.nfse.core.dto.TenantDto;
import br.com.nfse.persistence.service.CertificateService;
import br.com.nfse.persistence.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/tenant")
@RequiredArgsConstructor
@Tag(name = "Perfil", description = "Dados do cliente autenticado")
public class TenantProfileController {

    private final TenantService tenantService;
    private final CertificateService certificateService;

    @GetMapping("/me")
    @Operation(summary = "Retorna dados do cliente autenticado")
    public TenantDto me(Authentication authentication) {
        return tenantService.findById(principal(authentication).tenantId());
    }

    @GetMapping("/certificate")
    @Operation(summary = "Consulta o certificado digital do cliente autenticado")
    public ResponseEntity<CertificateInfoDto> getCertificate(Authentication authentication) {
        return certificateService.getCertificateInfo(principal(authentication).tenantId())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @PostMapping("/certificate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Upload do certificado digital A1 (.p12) do cliente autenticado")
    public void uploadCertificate(Authentication authentication,
                                  @RequestParam("file") MultipartFile file,
                                  @RequestParam("password") String password) throws IOException {
        certificateService.uploadCertificate(principal(authentication).tenantId(), file.getBytes(), password);
    }

    private TenantPrincipal principal(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TenantPrincipal p)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticação de tenant necessária");
        }
        return p;
    }
}
