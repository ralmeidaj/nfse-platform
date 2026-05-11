package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.CreateMunicipioConfigRequest;
import br.com.nfse.core.dto.MunicipioConfigDto;
import br.com.nfse.core.dto.UpdateMunicipioConfigRequest;
import br.com.nfse.core.enums.TipoIntegracao;
import br.com.nfse.core.exception.NfseException;
import br.com.nfse.core.exception.ResourceNotFoundException;
import br.com.nfse.persistence.entity.MunicipioConfigEntity;
import br.com.nfse.persistence.repository.MunicipioConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MunicipioConfigService {

    private final MunicipioConfigRepository repository;

    @Transactional(readOnly = true)
    public Page<MunicipioConfigDto> listAll(Pageable pageable) {
        return repository.findAll(pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public MunicipioConfigDto findById(UUID id) {
        return toDto(findEntityById(id));
    }

    @Transactional
    public MunicipioConfigDto create(CreateMunicipioConfigRequest request) {
        if (repository.existsByCodigoIbge(request.codigoIbge())) {
            throw new NfseException("CODIGO_IBGE_ALREADY_EXISTS",
                    "Município já configurado com código IBGE: " + request.codigoIbge());
        }
        MunicipioConfigEntity entity = MunicipioConfigEntity.builder()
                .codigoIbge(request.codigoIbge())
                .nome(request.nome())
                .tipoIntegracao(parseTipo(request.tipoIntegracao()))
                .urlHomologacao(request.urlHomologacao())
                .urlProducao(request.urlProducao())
                .ativo(request.ativo())
                .build();
        return toDto(repository.save(entity));
    }

    @Transactional
    public MunicipioConfigDto update(UUID id, UpdateMunicipioConfigRequest request) {
        MunicipioConfigEntity entity = findEntityById(id);
        entity.setNome(request.nome());
        entity.setTipoIntegracao(parseTipo(request.tipoIntegracao()));
        entity.setUrlHomologacao(request.urlHomologacao());
        entity.setUrlProducao(request.urlProducao());
        entity.setAtivo(request.ativo());
        return toDto(repository.save(entity));
    }

    @Transactional
    public void delete(UUID id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("MunicipioConfig", id.toString());
        }
        repository.deleteById(id);
    }

    private MunicipioConfigEntity findEntityById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MunicipioConfig", id.toString()));
    }

    private MunicipioConfigDto toDto(MunicipioConfigEntity e) {
        return new MunicipioConfigDto(
                e.getId(), e.getCodigoIbge(), e.getNome(),
                e.getTipoIntegracao().name(),
                e.getUrlHomologacao(), e.getUrlProducao(),
                e.isAtivo(), e.getCreatedAt());
    }

    private TipoIntegracao parseTipo(String value) {
        try { return TipoIntegracao.valueOf(value); }
        catch (IllegalArgumentException e) { return TipoIntegracao.PORTAL_NACIONAL; }
    }
}
