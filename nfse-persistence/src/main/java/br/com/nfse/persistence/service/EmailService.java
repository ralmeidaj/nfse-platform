package br.com.nfse.persistence.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@Slf4j
public class EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.from:${spring.mail.username:noreply@nfse.com.br}}")
    private String from;

    public void sendNfseIssued(String to, String nfseNumber, UUID requestId) {
        if (isDisabled(to)) return;
        send(to,
                "NFS-e emitida com sucesso — Nº " + nfseNumber,
                "Sua Nota Fiscal de Serviço Eletrônica foi emitida com sucesso.\n\n"
                + "Número da NFS-e : " + nfseNumber + "\n"
                + "ID da solicitação: " + requestId + "\n\n"
                + "Acesse o portal para visualizar o documento.");
    }

    public void sendNfseError(String to, String errorDetail, UUID requestId) {
        if (isDisabled(to)) return;
        send(to,
                "Falha na emissão da NFS-e — solicitação " + requestId,
                "Ocorreu um erro ao emitir sua Nota Fiscal de Serviço Eletrônica.\n\n"
                + "ID da solicitação: " + requestId + "\n"
                + "Detalhe do erro  : " + errorDetail + "\n\n"
                + "Entre em contato com o suporte caso o problema persista.");
    }

    public void sendScheduleItemFailed(String to, String scheduleNome, String errorDetail) {
        if (isDisabled(to)) return;
        send(to,
                "Falha definitiva no agendamento NFS-e: " + scheduleNome,
                "O item do agendamento \"" + scheduleNome + "\" atingiu o número máximo de tentativas sem sucesso.\n\n"
                + "Motivo: " + (errorDetail != null ? errorDetail : "Desconhecido") + "\n\n"
                + "Acesse o portal para reprocessar o item manualmente.");
    }

    public void sendNfseCancelled(String to, String nfseNumber, UUID requestId) {
        if (isDisabled(to)) return;
        send(to,
                "NFS-e cancelada — Nº " + nfseNumber,
                "Sua Nota Fiscal de Serviço Eletrônica foi cancelada.\n\n"
                + "Número da NFS-e : " + nfseNumber + "\n"
                + "ID da solicitação: " + requestId + "\n\n"
                + "Caso não tenha solicitado este cancelamento, entre em contato com o suporte.");
    }

    private void send(String to, String subject, String body) {
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            mailSender.send(msg);
            log.info("E-mail enviado: to={} assunto=\"{}\"", to, subject);
        } catch (Exception e) {
            log.warn("Falha ao enviar e-mail: to={} erro={}", to, e.getMessage());
        }
    }

    private boolean isDisabled(String to) {
        if (mailSender == null) {
            log.debug("JavaMailSender não configurado — e-mail ignorado");
            return true;
        }
        if (to == null || to.isBlank()) {
            log.debug("E-mail do destinatário não informado — e-mail ignorado");
            return true;
        }
        return false;
    }
}
