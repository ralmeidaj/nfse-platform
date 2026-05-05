package br.com.nfse.api.controller;

import br.com.nfse.api.security.JwtService;
import br.com.nfse.core.dto.LoginRequest;
import br.com.nfse.core.dto.LoginResponse;
import br.com.nfse.persistence.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Autenticação de clientes via usuário e senha")
public class AuthController {

    private final TenantService tenantService;
    private final JwtService jwtService;

    @PostMapping("/login")
    @Operation(summary = "Login com usuário e senha — retorna JWT para uso no frontend")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        var tenant = tenantService.findByCredentials(request.username(), request.password());
        String token = jwtService.generateToken(tenant.getId(), tenant.getCnpj());
        return new LoginResponse(token, tenant.getId().toString());
    }
}
