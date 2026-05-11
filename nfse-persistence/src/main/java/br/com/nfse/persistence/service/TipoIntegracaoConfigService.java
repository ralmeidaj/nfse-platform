package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.CreateTipoIntegracaoConfigRequest;
import br.com.nfse.core.dto.TipoIntegracaoConfigDto;
import br.com.nfse.core.dto.UpdateTipoIntegracaoConfigRequest;
import br.com.nfse.core.exception.NfseException;
import br.com.nfse.core.exception.ResourceNotFoundException;
import br.com.nfse.persistence.entity.TipoIntegracaoConfigEntity;
import br.com.nfse.persistence.repository.TipoIntegracaoConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TipoIntegracaoConfigService {

    private final TipoIntegracaoConfigRepository repository;

    @Transactional(readOnly = true)
    public List<TipoIntegracaoConfigDto> listAll() {
        return repository.findAllByOrderByLabelAsc().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public TipoIntegracaoConfigDto findById(UUID id) {
        return toDto(findEntityById(id));
    }

    @Transactional
    public TipoIntegracaoConfigDto create(CreateTipoIntegracaoConfigRequest request) {
        if (repository.existsByCodigo(request.codigo())) {
            throw new NfseException("CODIGO_ALREADY_EXISTS",
                    "Tipo de integração já existe com código: " + request.codigo());
        }
        TipoIntegracaoConfigEntity entity = TipoIntegracaoConfigEntity.builder()
                .codigo(request.codigo())
                .label(request.label())
                .descricao(request.descricao())
                .cor(request.cor())
                .ativo(request.ativo())
                .build();
        return toDto(repository.save(entity));
    }

    @Transactional
    public TipoIntegracaoConfigDto update(UUID id, UpdateTipoIntegracaoConfigRequest request) {
        TipoIntegracaoConfigEntity entity = findEntityById(id);
        entity.setLabel(request.label());
        entity.setDescricao(request.descricao());
        entity.setCor(request.cor());
        entity.setAtivo(request.ativo());
        return toDto(repository.save(entity));
    }

    @Transactional
    public void delete(UUID id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("TipoIntegracaoConfig", id.toString());
        }
        repository.deleteById(id);
    }

    private TipoIntegracaoConfigEntity findEntityById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TipoIntegracaoConfig", id.toString()));
    }

    private TipoIntegracaoConfigDto toDto(TipoIntegracaoConfigEntity e) {
        return new TipoIntegracaoConfigDto(
                e.getId(), e.getCodigo(), e.getLabel(),
                e.getDescricao(), e.getCor(), e.isAtivo(), e.getCreatedAt());
    }
}
