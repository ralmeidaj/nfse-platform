package br.com.nfse.api.controller;

import br.com.nfse.api.security.TenantPrincipal;
import br.com.nfse.core.dto.TenantDto;
import br.com.nfse.persistence.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/tenant")
@RequiredArgsConstructor
@Tag(name = "Perfil", description = "Dados do cliente autenticado")
public class TenantProfileController {

    private final TenantService tenantService;

    @GetMapping("/me")
    @Operation(summary = "Retorna dados do cliente autenticado")
    public TenantDto me(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TenantPrincipal principal)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticação de tenant necessária");
        }
        return tenantService.findById(principal.tenantId());
    }
}
