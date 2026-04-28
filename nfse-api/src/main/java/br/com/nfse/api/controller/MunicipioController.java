package br.com.nfse.api.controller;

import br.com.nfse.core.dto.MunicipioDto;
import br.com.nfse.persistence.service.MunicipioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/municipios")
@RequiredArgsConstructor
@Tag(name = "Municípios", description = "Municípios habilitados para emissão de NFS-e via Portal Nacional gov.br")
public class MunicipioController {

    private final MunicipioService municipioService;

    @GetMapping
    @Operation(
            summary = "Listar municípios habilitados",
            description = "Retorna municípios habilitados no Portal Nacional NFS-e gov.br. Dados cacheados por 24h e atualizados automaticamente."
    )
    public List<MunicipioDto> list(
            @RequestParam(required = false) String uf,
            @RequestParam(required = false) String nome) {
        return municipioService.list(uf, nome);
    }
}
