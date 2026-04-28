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
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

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
        Document dps = xmlBuilder.buildDps(payload);
        Document signed = xmlSigningService.sign(dps, certContent, certPassword);
        String xmlSigned = xmlBuilder.toXmlString(signed);

        String baseUrl = resolveBaseUrl(ambiente);
        log.debug("Enviando DPS para gov.br: ambiente={} url={}", ambiente, baseUrl);

        String rawResponse = webClientFactory.create(certContent, certPassword)
                .post()
                .uri(baseUrl + "/nfse")
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(xmlSigned)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        if (rawResponse == null || rawResponse.isBlank()) {
            throw new IllegalStateException("Resposta vazia da API gov.br NFS-e");
        }

        GovBrNfseResponse response;
        try {
            response = objectMapper.readValue(rawResponse, GovBrNfseResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao deserializar resposta do gov.br: " + rawResponse, e);
        }

        log.info("NFS-e emitida no gov.br: numero={}", response.numero());

        return new NfseEmissaoResult(
                response.numero(),
                response.codigoVerificacao(),
                xmlSigned,
                response.urlDanfse(),
                rawResponse
        );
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
    public List<MunicipioDto> listMunicipios(String ambiente) {
        String baseUrl = resolveBaseUrl(ambiente);
        log.debug("Consultando municípios habilitados no gov.br: ambiente={}", ambiente);

        String raw = webClientFactory.createPublic()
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

    private String resolveBaseUrl(String ambiente) {
        return "PRODUCAO".equalsIgnoreCase(ambiente) ? urlProducao : urlHomologacao;
    }
}
