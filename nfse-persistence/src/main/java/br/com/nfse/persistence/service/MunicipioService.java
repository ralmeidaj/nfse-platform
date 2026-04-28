package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.MunicipioDto;
import br.com.nfse.core.port.GovBrNfsePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class MunicipioService {

    private final GovBrNfsePort govBrNfsePort;

    @Value("${nfse.govbr.ambiente:HOMOLOGACAO}")
    private String ambiente;

    private volatile List<MunicipioDto> cache = List.of();
    private volatile OffsetDateTime lastAttemptedAt;

    public List<MunicipioDto> list(String uf, String nome) {
        if (cache.isEmpty() && shouldAttemptRefresh()) {
            refresh();
        }
        return cache.stream()
                .filter(m -> uf == null || m.uf().equalsIgnoreCase(uf))
                .filter(m -> nome == null || m.nome().toLowerCase().contains(nome.toLowerCase()))
                .toList();
    }

    private boolean shouldAttemptRefresh() {
        if (lastAttemptedAt == null) return true;
        return lastAttemptedAt.isBefore(OffsetDateTime.now().minusMinutes(5));
    }

    @Scheduled(fixedDelayString = "${nfse.municipios.cache-refresh-ms:86400000}")
    public void refresh() {
        lastAttemptedAt = OffsetDateTime.now();
        try {
            List<MunicipioDto> municipios = govBrNfsePort.listMunicipios(ambiente);
            cache = municipios;
            log.info("Cache de municípios atualizado: {} municípios", municipios.size());
        } catch (Exception e) {
            log.error("Falha ao atualizar cache de municípios do gov.br: {}", e.getMessage());
        }
    }
}
