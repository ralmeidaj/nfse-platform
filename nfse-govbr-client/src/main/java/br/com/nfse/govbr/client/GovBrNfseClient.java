package br.com.nfse.govbr.client;

import br.com.nfse.core.dto.MunicipioDto;
import br.com.nfse.core.port.GovBrNfsePort;
import br.com.nfse.govbr.xml.AbrasafXmlBuilder;
import br.com.nfse.govbr.xml.XmlSigningService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.w3c.dom.Document;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class GovBrNfseClient implements GovBrNfsePort {

    private final AbrasafXmlBuilder xmlBuilder;
    private final XmlSigningService xmlSigningService;
    private final MtlsWebClientFactory webClientFactory;
    private final ObjectMapper objectMapper;

    @Value("${nfse.govbr.url.homologacao:https://adn.producaorestrita.nfse.gov.br}")
    private String urlHomologacao;

    @Value("${nfse.govbr.url.producao:https://adn.nfse.gov.br}")
    private String urlProducao;

    @Override
    public NfseEmissaoResult emitir(Map<String, Object> payload, byte[] certContent, String certPassword, String ambiente) {
        Document dps = xmlBuilder.buildDps(payload, ambiente);
        Document dpsSigned = xmlSigningService.sign(dps, certContent, certPassword);
        String xmlSigned = xmlBuilder.toXmlString(dpsSigned);

        String baseUrl = resolveBaseUrl(ambiente);
        log.info("DPS XML gerado:\n{}", xmlSigned);
        log.debug("Enviando DPS para gov.br: ambiente={} url={}", ambiente, baseUrl);

        String dpsEncoded = gzipBase64(xmlSigned);

        ResponseEntity<String> httpResponse;
        try {
            httpResponse = webClientFactory.create(certContent, certPassword)
                    .post()
                    .uri(baseUrl + "/nfse")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Accept", "application/json")
                    .bodyValue(Map.of("dpsXmlGZipB64", dpsEncoded))
                    .retrieve()
                    .toEntity(String.class)
                    .block();
        } catch (WebClientResponseException e) {
            String body = e.getResponseBodyAsString();
            log.error("Erro gov.br NFS-e HTTP {}: {}", e.getStatusCode().value(), body);
            throw new IllegalStateException("gov.br NFS-e erro " + e.getStatusCode().value() + ": " + body, e);
        }

        if (httpResponse == null || httpResponse.getBody() == null || httpResponse.getBody().isBlank()) {
            throw new IllegalStateException("Resposta vazia da API gov.br NFS-e");
        }

        String rawResponse = httpResponse.getBody();
        int statusCode = httpResponse.getStatusCode().value();

        if (statusCode == 202) {
            GovBrProtocolResponse proto;
            try {
                proto = objectMapper.readValue(rawResponse, GovBrProtocolResponse.class);
            } catch (Exception e) {
                throw new IllegalStateException("Erro ao deserializar protocolo assíncrono do gov.br: " + rawResponse, e);
            }
            log.info("NFS-e em processamento assíncrono no gov.br: protocolo={}", proto.protocolo());
            return NfseEmissaoResult.async(xmlSigned, rawResponse, proto.protocolo());
        }

        GovBrNfseResponse response;
        try {
            response = objectMapper.readValue(rawResponse, GovBrNfseResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao deserializar resposta do gov.br: " + rawResponse, e);
        }

        log.info("NFS-e emitida no gov.br: numero={}", response.numero());
        return NfseEmissaoResult.sync(response.numero(), response.codigoVerificacao(), xmlSigned, response.urlDanfse(), rawResponse);
    }

    @Override
    public Optional<NfseEmissaoResult> consultarLote(String protocolo, byte[] certContent, String certPassword, String ambiente) {
        String baseUrl = resolveBaseUrl(ambiente);
        log.debug("Consultando lote gov.br: protocolo={}", protocolo);

        String rawResponse = webClientFactory.create(certContent, certPassword)
                .get()
                .uri(baseUrl + "/lote-rps/" + protocolo)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        if (rawResponse == null || rawResponse.isBlank()) {
            return Optional.empty();
        }

        GovBrLoteStatusResponse lote;
        try {
            lote = objectMapper.readValue(rawResponse, GovBrLoteStatusResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao deserializar status do lote gov.br: " + rawResponse, e);
        }

        if (lote.situacao() == null || "PROCESSANDO".equalsIgnoreCase(lote.situacao())) {
            log.debug("Lote ainda em processamento no gov.br: protocolo={}", protocolo);
            return Optional.empty();
        }

        if ("ERRO".equalsIgnoreCase(lote.situacao())) {
            throw new IllegalStateException("Gov.br retornou erro para lote " + protocolo + ": " + lote.mensagem());
        }

        GovBrNfseResponse nfse = lote.nfse();
        if (nfse == null) {
            return Optional.empty();
        }

        log.info("Lote processado pelo gov.br: protocolo={} numero={}", protocolo, nfse.numero());
        return Optional.of(NfseEmissaoResult.sync(nfse.numero(), nfse.codigoVerificacao(), null, nfse.urlDanfse(), rawResponse));
    }

    @Override
    public NfseCancelamentoResult cancelar(String nfseNumber, String cnpjPrestador, String motivo,
                                           byte[] certContent, String certPassword, String ambiente) {
        String baseUrl = resolveBaseUrl(ambiente);
        log.debug("Cancelando NFS-e: numero={} ambiente={}", nfseNumber, ambiente);

        String xmlCancelamento = xmlBuilder.buildCancelamento(nfseNumber, cnpjPrestador, motivo);
        Document docSigned = xmlSigningService.sign(
                xmlBuilder.parseXml(xmlCancelamento), certContent, certPassword);
        String xmlSigned = xmlBuilder.toXmlString(docSigned);

        String rawResponse = webClientFactory.create(certContent, certPassword)
                .delete()
                .uri(baseUrl + "/nfse/" + nfseNumber)
                .header("Content-Type", MediaType.APPLICATION_XML_VALUE)
                .retrieve()
                .bodyToMono(String.class)
                .defaultIfEmpty("")
                .block();

        log.info("NFS-e cancelada no gov.br: numero={}", nfseNumber);

        return new NfseCancelamentoResult(xmlSigned, rawResponse != null ? rawResponse : "");
    }

    @Override
    public byte[] downloadPdf(String pdfUrl, byte[] certContent, String certPassword) {
        log.debug("Baixando PDF DANFSe: url={}", pdfUrl);
        byte[] content = webClientFactory.create(certContent, certPassword)
                .get()
                .uri(pdfUrl)
                .accept(MediaType.APPLICATION_PDF)
                .retrieve()
                .bodyToMono(byte[].class)
                .block();
        if (content == null || content.length == 0) {
            throw new IllegalStateException("PDF vazio retornado pelo gov.br para URL: " + pdfUrl);
        }
        log.info("PDF baixado: {} bytes, url={}", content.length, pdfUrl);
        return content;
    }

    @Override
    public List<MunicipioDto> listMunicipios(String ambiente, byte[] certContent, String certPassword) {
        String baseUrl = resolveBaseUrl(ambiente);
        log.debug("Consultando municípios habilitados no gov.br: ambiente={}", ambiente);

        String raw = webClientFactory.create(certContent, certPassword)
                .get()
                .uri(baseUrl + "/municipios")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10))
                .block();

        if (raw == null || raw.isBlank()) {
            return List.of();
        }

        try {
            MunicipioGovBrResponse[] responses = objectMapper.readValue(raw, MunicipioGovBrResponse[].class);
            return Arrays.stream(responses)
                    .map(r -> new MunicipioDto(r.codigoIbge(), r.nome(), r.uf(), r.dataAtivacao()))
                    .toList();
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao deserializar lista de municípios do gov.br", e);
        }
    }

    private String gzipBase64(String xml) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
                gzip.write(xml.getBytes(StandardCharsets.UTF_8));
            }
            return Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao compactar XML DPS", e);
        }
    }

    private String resolveBaseUrl(String ambiente) {
        return "PRODUCAO".equalsIgnoreCase(ambiente) ? urlProducao : urlHomologacao;
    }
}
