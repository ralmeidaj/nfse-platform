package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.*;
import br.com.nfse.core.exception.ResourceNotFoundException;
import br.com.nfse.persistence.entity.*;
import br.com.nfse.persistence.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NfseScheduleService {

    private final NfseScheduleRepository scheduleRepository;
    private final NfseScheduleItemRepository itemRepository;
    private final NfseScheduleExecucaoRepository execucaoRepository;
    private final TenantRepository tenantRepository;

    @Transactional(readOnly = true)
    public List<NfseScheduleDto> list(UUID tenantId) {
        return scheduleRepository.findByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream().map(s -> toDto(s, true)).toList();
    }

    @Transactional(readOnly = true)
    public NfseScheduleDto get(UUID id, UUID tenantId) {
        NfseScheduleEntity schedule = scheduleRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", id.toString()));
        return toDto(schedule, true);
    }

    @Transactional
    public NfseScheduleDto create(UUID tenantId, CreateScheduleRequest request) {
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId.toString()));

        NfseScheduleEntity schedule = NfseScheduleEntity.builder()
                .tenant(tenant)
                .nome(request.nome())
                .diaExecucao((short) request.diaExecucao())
                .maxTentativas((short) request.maxTentativas())
                .ativo(true)
                .proximoEnvio(nextExecutionDate(request.diaExecucao()))
                .build();

        if (request.items() != null) {
            for (var itemReq : request.items()) {
                schedule.getItems().add(buildItem(itemReq, schedule));
            }
        }

        return toDto(scheduleRepository.save(schedule), true);
    }

    @Transactional
    public NfseScheduleDto update(UUID id, UUID tenantId, UpdateScheduleRequest request) {
        NfseScheduleEntity schedule = scheduleRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", id.toString()));

        boolean dayChanged = schedule.getDiaExecucao() != (short) request.diaExecucao();
        schedule.setNome(request.nome());
        schedule.setDiaExecucao((short) request.diaExecucao());
        schedule.setMaxTentativas((short) request.maxTentativas());
        schedule.setAtivo(request.ativo());
        if (dayChanged) {
            schedule.setProximoEnvio(nextExecutionDate(request.diaExecucao()));
        }

        return toDto(scheduleRepository.save(schedule), true);
    }

    @Transactional
    public NfseScheduleItemDto addItem(UUID scheduleId, UUID tenantId,
                                       CreateScheduleRequest.CreateScheduleItemRequest request) {
        NfseScheduleEntity schedule = scheduleRepository.findByIdAndTenantId(scheduleId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", scheduleId.toString()));
        return toItemDto(itemRepository.save(buildItem(request, schedule)));
    }

    @Transactional
    public NfseScheduleItemDto updateItem(UUID scheduleId, UUID itemId, UUID tenantId,
                                          CreateScheduleRequest.CreateScheduleItemRequest request) {
        NfseScheduleEntity schedule = scheduleRepository.findByIdAndTenantId(scheduleId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", scheduleId.toString()));
        NfseScheduleItemEntity item = itemRepository.findById(itemId)
                .filter(i -> i.getSchedule().getId().equals(schedule.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Item", itemId.toString()));

        item.setPrestadorCnpj(request.prestadorCnpj());
        item.setPrestadorRazaoSocial(request.prestadorRazaoSocial());
        item.setPrestadorNomeFantasia(request.prestadorNomeFantasia());
        item.setPrestadorCodigoMunicipio(request.prestadorCodigoMunicipio());
        item.setTomadorCnpj(request.tomadorCnpj());
        item.setTomadorCpf(request.tomadorCpf());
        item.setTomadorRazaoSocial(request.tomadorRazaoSocial());
        item.setTomadorEmail(request.tomadorEmail());
        item.setServicoCodigo(request.servicoCodigo());
        item.setServicoDiscriminacao(request.servicoDiscriminacao());
        item.setServicoValor(request.servicoValor());
        item.setServicoAliquota(request.servicoAliquota());
        item.setServicoCodigoMunicipioIncidencia(request.servicoCodigoMunicipioIncidencia());
        item.setServicoCnae(request.servicoCnae());
        item.setExternalRef(request.externalRef());

        return toItemDto(itemRepository.save(item));
    }

    @Transactional
    public void deactivateItem(UUID scheduleId, UUID itemId, UUID tenantId) {
        NfseScheduleEntity schedule = scheduleRepository.findByIdAndTenantId(scheduleId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", scheduleId.toString()));
        NfseScheduleItemEntity item = itemRepository.findById(itemId)
                .filter(i -> i.getSchedule().getId().equals(schedule.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Item", itemId.toString()));
        item.setAtivo(false);
        itemRepository.save(item);
    }

    @Transactional
    public void reprocessItem(UUID scheduleId, UUID itemId, UUID tenantId) {
        NfseScheduleEntity schedule = scheduleRepository.findByIdAndTenantId(scheduleId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", scheduleId.toString()));
        NfseScheduleItemEntity item = itemRepository.findById(itemId)
                .filter(i -> i.getSchedule().getId().equals(schedule.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Item", itemId.toString()));
        item.setStatusCiclo(NfseScheduleItemStatus.PENDENTE);
        item.setTentativasCiclo((short) 0);
        item.setNfseRequestId(null);
        itemRepository.save(item);
    }

    @Transactional(readOnly = true)
    public List<NfseScheduleExecucaoDto> listExecucoes(UUID scheduleId, UUID tenantId) {
        scheduleRepository.findByIdAndTenantId(scheduleId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Agendamento", scheduleId.toString()));
        return execucaoRepository.findByScheduleIdOrderByExecutadoEmDesc(scheduleId)
                .stream().map(this::toExecucaoDto).toList();
    }

    private NfseScheduleItemEntity buildItem(CreateScheduleRequest.CreateScheduleItemRequest req,
                                              NfseScheduleEntity schedule) {
        return NfseScheduleItemEntity.builder()
                .schedule(schedule)
                .prestadorCnpj(req.prestadorCnpj())
                .prestadorRazaoSocial(req.prestadorRazaoSocial())
                .prestadorNomeFantasia(req.prestadorNomeFantasia())
                .prestadorCodigoMunicipio(req.prestadorCodigoMunicipio())
                .tomadorCnpj(req.tomadorCnpj())
                .tomadorCpf(req.tomadorCpf())
                .tomadorRazaoSocial(req.tomadorRazaoSocial())
                .tomadorEmail(req.tomadorEmail())
                .servicoCodigo(req.servicoCodigo())
                .servicoDiscriminacao(req.servicoDiscriminacao())
                .servicoValor(req.servicoValor())
                .servicoAliquota(req.servicoAliquota())
                .servicoCodigoMunicipioIncidencia(req.servicoCodigoMunicipioIncidencia())
                .servicoCnae(req.servicoCnae())
                .externalRef(req.externalRef())
                .build();
    }

    public LocalDate nextExecutionDate(int diaExecucao) {
        LocalDate today = LocalDate.now();
        LocalDate candidate = today.withDayOfMonth(Math.min(diaExecucao, today.lengthOfMonth()));
        if (!candidate.isAfter(today)) {
            LocalDate nextMonth = today.plusMonths(1);
            candidate = nextMonth.withDayOfMonth(Math.min(diaExecucao, nextMonth.lengthOfMonth()));
        }
        return candidate;
    }

    private NfseScheduleDto toDto(NfseScheduleEntity e, boolean withItems) {
        List<NfseScheduleItemDto> items = withItems
                ? e.getItems().stream().map(this::toItemDto).toList()
                : List.of();
        return new NfseScheduleDto(e.getId(), e.getNome(), e.getDiaExecucao(), e.isAtivo(),
                e.getMaxTentativas(), e.getProximoEnvio(), e.getCreatedAt(), items);
    }

    public NfseScheduleItemDto toItemDto(NfseScheduleItemEntity i) {
        return new NfseScheduleItemDto(
                i.getId(),
                i.getPrestadorCnpj(), i.getPrestadorRazaoSocial(), i.getPrestadorNomeFantasia(),
                i.getPrestadorCodigoMunicipio(),
                i.getTomadorCnpj(), i.getTomadorCpf(), i.getTomadorRazaoSocial(), i.getTomadorEmail(),
                i.getServicoCodigo(), i.getServicoDiscriminacao(),
                i.getServicoValor(), i.getServicoAliquota(), i.getServicoCodigoMunicipioIncidencia(),
                i.getServicoCnae(),
                i.isAtivo(), i.getStatusCiclo().name(), i.getTentativasCiclo(),
                i.getNfseRequestId(), i.getExternalRef(), i.getCreatedAt());
    }

    private NfseScheduleExecucaoDto toExecucaoDto(NfseScheduleExecucaoEntity e) {
        return new NfseScheduleExecucaoDto(
                e.getId(), e.getItem().getId(),
                e.getExecutadoEm(), e.getTentativa(), e.getStatus(),
                e.getNfseRequestId(), e.getErroDetalhe());
    }
}
