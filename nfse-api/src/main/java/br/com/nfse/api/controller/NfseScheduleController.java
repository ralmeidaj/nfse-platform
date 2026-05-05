package br.com.nfse.api.controller;

import br.com.nfse.api.security.TenantPrincipal;
import br.com.nfse.core.dto.*;
import br.com.nfse.persistence.service.NfseScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/schedules")
@RequiredArgsConstructor
@Tag(name = "Agendamentos", description = "Emissão recorrente mensal de NFS-e")
@SecurityRequirement(name = "ApiKeyAuth")
public class NfseScheduleController {

    private final NfseScheduleService scheduleService;

    @GetMapping
    @Operation(summary = "Listar agendamentos do cliente")
    public List<NfseScheduleDto> list(@AuthenticationPrincipal TenantPrincipal principal) {
        return scheduleService.list(principal.tenantId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar novo agendamento")
    public NfseScheduleDto create(
            @AuthenticationPrincipal TenantPrincipal principal,
            @Valid @RequestBody CreateScheduleRequest request) {
        return scheduleService.create(principal.tenantId(), request);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar agendamento por ID")
    public NfseScheduleDto get(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id) {
        return scheduleService.get(id, principal.tenantId());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar agendamento")
    public NfseScheduleDto update(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateScheduleRequest request) {
        return scheduleService.update(id, principal.tenantId(), request);
    }

    @PostMapping("/{id}/items")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Adicionar destinatário ao agendamento")
    public NfseScheduleItemDto addItem(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody CreateScheduleRequest.CreateScheduleItemRequest request) {
        return scheduleService.addItem(id, principal.tenantId(), request);
    }

    @PutMapping("/{id}/items/{itemId}")
    @Operation(summary = "Atualizar destinatário do agendamento")
    public NfseScheduleItemDto updateItem(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID itemId,
            @Valid @RequestBody CreateScheduleRequest.CreateScheduleItemRequest request) {
        return scheduleService.updateItem(id, itemId, principal.tenantId(), request);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desativar destinatário do agendamento")
    public void deactivateItem(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID itemId) {
        scheduleService.deactivateItem(id, itemId, principal.tenantId());
    }

    @PostMapping("/{id}/items/{itemId}/reprocess")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reprocessar item com falha definitiva")
    public void reprocess(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID itemId) {
        scheduleService.reprocessItem(id, itemId, principal.tenantId());
    }

    @GetMapping("/{id}/execucoes")
    @Operation(summary = "Histórico de execuções do agendamento")
    public List<NfseScheduleExecucaoDto> listExecucoes(
            @AuthenticationPrincipal TenantPrincipal principal,
            @PathVariable UUID id) {
        return scheduleService.listExecucoes(id, principal.tenantId());
    }
}
