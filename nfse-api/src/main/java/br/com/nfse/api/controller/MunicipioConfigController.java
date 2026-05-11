package br.com.nfse.api.controller;

import br.com.nfse.core.dto.CreateMunicipioConfigRequest;
import br.com.nfse.core.dto.MunicipioConfigDto;
import br.com.nfse.core.dto.UpdateMunicipioConfigRequest;
import br.com.nfse.persistence.service.MunicipioConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/admin/municipios")
@RequiredArgsConstructor
@Tag(name = "Municípios Config (Admin)", description = "Configuração de integração por município")
public class MunicipioConfigController {

    private final MunicipioConfigService service;

    @GetMapping
    @Operation(summary = "Listar configurações de municípios")
    public Page<MunicipioConfigDto> listAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.listAll(PageRequest.of(page, size, Sort.by("nome")));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar configuração de município por ID")
    public MunicipioConfigDto findById(@PathVariable UUID id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar configuração de município")
    public MunicipioConfigDto create(@Valid @RequestBody CreateMunicipioConfigRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar configuração de município")
    public MunicipioConfigDto update(@PathVariable UUID id,
                                     @Valid @RequestBody UpdateMunicipioConfigRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover configuração de município")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
