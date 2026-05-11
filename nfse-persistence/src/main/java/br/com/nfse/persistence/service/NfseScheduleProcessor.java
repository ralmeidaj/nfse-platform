package br.com.nfse.persistence.service;

import br.com.nfse.core.dto.EmitirNfseRequest;
import br.com.nfse.core.dto.NfseRequestDto;
import br.com.nfse.persistence.entity.*;
import br.com.nfse.persistence.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class NfseScheduleProcessor {

    private final NfseScheduleItemRepository itemRepository;
    private final NfseScheduleRepository scheduleRepository;
    private final NfseScheduleExecucaoRepository execucaoRepository;
    private final NfseRequestService nfseRequestService;
    private final EmailService emailService;

    @Scheduled(cron = "${nfse.schedule.submit-cron:0 0 7 * * *}")
    @Transactional
    public void submitPendingItems() {
        LocalDate today = LocalDate.now();
        List<NfseScheduleItemEntity> items = itemRepository.findItemsToSubmit(today);
        if (items.isEmpty()) return;

        // Reset SUCESSO items from previous cycle for schedules starting a new cycle
        items.stream()
                .filter(i -> i.getTentativasCiclo() == 0)
                .map(i -> i.getSchedule().getId())
                .distinct()
                .forEach(itemRepository::resetSucessoItemsForSchedule);

        for (NfseScheduleItemEntity item : items) {
            try {
                EmitirNfseRequest emitirRequest = buildEmitirRequest(item);
                NfseRequestDto requestDto = nfseRequestService.submitRequest(
                        item.getSchedule().getTenant().getId(), emitirRequest);

                item.setStatusCiclo(NfseScheduleItemStatus.AGUARDANDO);
                item.setTentativasCiclo((short) (item.getTentativasCiclo() + 1));
                item.setNfseRequestId(requestDto.requestId());
                itemRepository.save(item);

                execucaoRepository.save(NfseScheduleExecucaoEntity.builder()
                        .schedule(item.getSchedule())
                        .item(item)
                        .tentativa(item.getTentativasCiclo())
                        .status("ENVIADO")
                        .nfseRequestId(requestDto.requestId())
                        .build());

                log.info("Schedule item submetido: itemId={} requestId={}", item.getId(), requestDto.requestId());
            } catch (Exception e) {
                log.error("Erro ao submeter schedule item: itemId={}", item.getId(), e);
            }
        }

        // Advance proximo_envio for schedules that just started a new cycle (first attempt = 1)
        items.stream()
                .filter(i -> i.getTentativasCiclo() == 1)
                .map(NfseScheduleItemEntity::getSchedule)
                .distinct()
                .forEach(s -> {
                    LocalDate next = nextExecutionDate(s.getDiaExecucao(), today);
                    s.setProximoEnvio(next);
                    scheduleRepository.save(s);
                    log.info("Agendamento avançado: scheduleId={} proximoEnvio={}", s.getId(), next);
                });
    }

    @Scheduled(fixedDelayString = "${nfse.schedule.check-delay-ms:300000}")
    @Transactional
    public void checkAguardandoItems() {
        List<NfseScheduleItemEntity> aguardando = itemRepository.findByStatusCiclo(NfseScheduleItemStatus.AGUARDANDO);
        if (aguardando.isEmpty()) return;

        for (NfseScheduleItemEntity item : aguardando) {
            if (item.getNfseRequestId() == null) continue;
            try {
                NfseRequestDto requestDto = nfseRequestService.findById(item.getNfseRequestId());
                String status = requestDto.status();

                if ("ISSUED".equals(status)) {
                    item.setStatusCiclo(NfseScheduleItemStatus.SUCESSO);
                    itemRepository.save(item);

                    execucaoRepository.save(NfseScheduleExecucaoEntity.builder()
                            .schedule(item.getSchedule())
                            .item(item)
                            .tentativa(item.getTentativasCiclo())
                            .status("SUCESSO")
                            .nfseRequestId(item.getNfseRequestId())
                            .build());

                    log.info("Schedule item emitido com sucesso: itemId={}", item.getId());

                } else if ("ERROR".equals(status)) {
                    short maxTentativas = item.getSchedule().getMaxTentativas();

                    if (item.getTentativasCiclo() >= maxTentativas) {
                        item.setStatusCiclo(NfseScheduleItemStatus.FALHA_DEFINITIVA);
                        itemRepository.save(item);

                        execucaoRepository.save(NfseScheduleExecucaoEntity.builder()
                                .schedule(item.getSchedule())
                                .item(item)
                                .tentativa(item.getTentativasCiclo())
                                .status("FALHA_DEFINITIVA")
                                .nfseRequestId(item.getNfseRequestId())
                                .erroDetalhe(requestDto.errorDetail())
                                .build());

                        emailService.sendScheduleItemFailed(
                                item.getTomadorEmail(),
                                item.getSchedule().getNome(),
                                requestDto.errorDetail());

                        log.warn("Schedule item com falha definitiva: itemId={}", item.getId());
                    } else {
                        item.setStatusCiclo(NfseScheduleItemStatus.PENDENTE);
                        itemRepository.save(item);

                        execucaoRepository.save(NfseScheduleExecucaoEntity.builder()
                                .schedule(item.getSchedule())
                                .item(item)
                                .tentativa(item.getTentativasCiclo())
                                .status("FALHA")
                                .nfseRequestId(item.getNfseRequestId())
                                .erroDetalhe(requestDto.errorDetail())
                                .build());

                        log.warn("Schedule item falhou, será retentado amanhã: itemId={} tentativa={}",
                                item.getId(), item.getTentativasCiclo());
                    }
                }
            } catch (Exception e) {
                log.error("Erro ao verificar status do schedule item: itemId={}", item.getId(), e);
            }
        }
    }

    private EmitirNfseRequest buildEmitirRequest(NfseScheduleItemEntity item) {
        return new EmitirNfseRequest(
                item.getExternalRef(),
                new EmitirNfseRequest.Prestador(
                        item.getPrestadorCnpj(),
                        item.getPrestadorRazaoSocial(),
                        item.getPrestadorNomeFantasia(),
                        item.getPrestadorCodigoMunicipio()),
                new EmitirNfseRequest.Tomador(
                        item.getTomadorCnpj(),
                        item.getTomadorCpf(),
                        item.getTomadorRazaoSocial(),
                        item.getTomadorEmail(),
                        null, null, null, null, null, null),
                new EmitirNfseRequest.Servico(
                        item.getServicoCodigo(),
                        item.getServicoDiscriminacao(),
                        item.getServicoValor(),
                        item.getServicoAliquota(),
                        item.getServicoCodigoMunicipioIncidencia(),
                        item.getServicoCnae())
        );
    }

    private LocalDate nextExecutionDate(short diaExecucao, LocalDate from) {
        LocalDate nextMonth = from.plusMonths(1);
        return nextMonth.withDayOfMonth(Math.min(diaExecucao, nextMonth.lengthOfMonth()));
    }
}
