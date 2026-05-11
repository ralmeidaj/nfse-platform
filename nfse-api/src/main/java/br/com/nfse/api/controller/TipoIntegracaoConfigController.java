package br.com.nfse.api.controller;

import br.com.nfse.core.dto.CreateTipoIntegracaoConfigRequest;
import br.com.nfse.core.dto.TipoIntegracaoConfigDto;
import br.com.nfse.core.dto.UpdateTipoIntegracaoConfigRequest;
import br.com.nfse.persistence.service.TipoIntegracaoConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/admin/tipos-integracao")
@RequiredArgsConstructor
@Tag(name = "Tipos de Integração (Admin)", description = "Cadastro de tipos de integração NFS-e")
public class TipoIntegracaoConfigController {

    private final TipoIntegracaoConfigService service;

    @GetMapping
    @Operation(summary = "Listar tipos de integração")
    public List<TipoIntegracaoConfigDto> listAll() {
        return service.listAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar tipo de integração por ID")
    public TipoIntegracaoConfigDto findById(@PathVariable UUID id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar tipo de integração")
    public TipoIntegracaoConfigDto create(@Valid @RequestBody CreateTipoIntegracaoConfigRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar tipo de integração")
    public TipoIntegracaoConfigDto update(@PathVariable UUID id,
                                          @Valid @RequestBody UpdateTipoIntegracaoConfigRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover tipo de integração")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
