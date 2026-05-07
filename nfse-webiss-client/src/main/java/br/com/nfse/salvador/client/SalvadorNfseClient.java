package br.com.nfse.salvador.client;

import br.com.nfse.core.port.SalvadorNfsePort;
import br.com.nfse.salvador.xml.SalvadorRpsXmlBuilder;
import br.com.nfse.salvador.xml.SalvadorXmlSigningService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SalvadorNfseClient implements SalvadorNfsePort {

    private static final String PATH_ENVIO_LOTE    = "/rps/ENVIOLOTERPS/EnvioLoteRPS.svc";
    private static final String PATH_SITUACAO_LOTE = "/rps/CONSULTASITUACAOLOTERPS/ConsultaSituacaoLoteRPS.svc";
    private static final String PATH_CONSULTA_NFSE = "/rps/CONSULTANFSERPS/ConsultaNfseRPS.svc";

    private static final String ACTION_ENVIAR    = "http://tempuri.org/IEnvioLoteRPS/EnviarLoteRps";
    private static final String ACTION_SITUACAO  = "http://tempuri.org/IConsultaSituacaoLoteRPS/ConsultarSituacaoLoteRps";
    private static final String ACTION_CONSULTAR = "http://tempuri.org/IConsultaNfseRPS/ConsultarNfseRps";

    private final SalvadorRpsXmlBuilder xmlBuilder;
    private final SalvadorXmlSigningService signingService;

    @Override
    public String emitirLote(Map<String, Object> payload, long rpsNumero,
                             byte[] certContent, String certPassword, String wsBaseUrl) {
        Document doc    = xmlBuilder.buildEnviarLoteRps(payload, rpsNumero);
        Document signed = signingService.sign(doc, certContent, certPassword);
        String dadosXml = xmlBuilder.toXmlString(signed);
        String cabecalho = xmlBuilder.buildCabecalho();

        log.info("Salvador EnviarLoteRps XML:\n{}", dadosXml);

        String soapBody = buildSoapEnvelope("tem:EnviarLoteRps", cabecalho, dadosXml);
        String rawResponse = post(wsBaseUrl + PATH_ENVIO_LOTE, ACTION_ENVIAR, soapBody, certContent, certPassword);

        log.info("Salvador EnviarLoteRps resposta: {}", rawResponse);
        return extrairProtocolo(rawResponse);
    }

    @Override
    public Optional<SalvadorEmissaoResult> consultarNfse(String protocolo, long rpsNumero,
                                                          String cnpjPrestador, String inscricaoMunicipal,
                                                          byte[] certContent, String certPassword, String wsBaseUrl) {
        // 1. Verificar situação do lote
        String situacaoXml = xmlBuilder.buildConsultarSituacaoLoteRps(protocolo, cnpjPrestador, inscricaoMunicipal);
        String cabecalho   = xmlBuilder.buildCabecalho();
        String soapSituacao = buildSoapEnvelope("tem:ConsultarSituacaoLoteRps", cabecalho, situacaoXml);
        String situacaoResp = post(wsBaseUrl + PATH_SITUACAO_LOTE, ACTION_SITUACAO, soapSituacao, certContent, certPassword);

        log.debug("Salvador ConsultarSituacaoLoteRps resposta: {}", situacaoResp);
        int situacao = extrairSituacao(situacaoResp);

        // 1=Não recebido, 2=Não processado, 3=Processado c/ erro, 4=Processado c/ sucesso
        if (situacao == 3) {
            String erroMsg = extrairMensagemErro(situacaoResp);
            throw new IllegalStateException("Lote Salvador processado com erro: " + erroMsg);
        }
        if (situacao != 4) {
            log.debug("Lote Salvador ainda em processamento: protocolo={} situacao={}", protocolo, situacao);
            return Optional.empty();
        }

        // 2. Buscar NFS-e emitida
        String consultaXml  = xmlBuilder.buildConsultarNfseRps(rpsNumero, cnpjPrestador, inscricaoMunicipal);
        String soapConsulta = buildSoapEnvelope("tem:ConsultarNfseRps", cabecalho, consultaXml);
        String consultaResp = post(wsBaseUrl + PATH_CONSULTA_NFSE, ACTION_CONSULTAR, soapConsulta, certContent, certPassword);

        log.info("Salvador ConsultarNfseRps resposta: {}", consultaResp);
        return Optional.of(parseNfseResponse(consultaResp));
    }

    // ── internals ────────────────────────────────────────────────────────────

    private String buildSoapEnvelope(String method, String cabecalho, String dados) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
               "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"" +
               " xmlns:tem=\"http://tempuri.org/\">" +
               "<soapenv:Header/>" +
               "<soapenv:Body>" +
               "<" + method + ">" +
               "<tem:nfseCabecMsg><![CDATA[" + cabecalho + "]]></tem:nfseCabecMsg>" +
               "<tem:nfseDadosMsg><![CDATA[" + dados + "]]></tem:nfseDadosMsg>" +
               "</" + method + ">" +
               "</soapenv:Body>" +
               "</soapenv:Envelope>";
    }

    private String post(String url, String soapAction, String body, byte[] certContent, String certPassword) {
        try {
            HttpClient client = buildHttpClient(certContent, certPassword);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "text/xml; charset=utf-8")
                    .header("SOAPAction", "\"" + soapAction + "\"")
                    .version(HttpClient.Version.HTTP_1_1)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            String responseBody = response.body();

            if (response.statusCode() >= 400) {
                throw new IllegalStateException("Salvador WS HTTP " + response.statusCode() + ": " + responseBody);
            }
            return responseBody;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao chamar Salvador WS [" + url + "]: " + e.getMessage(), e);
        }
    }

    private String extrairProtocolo(String rawResponse) {
        Document doc = parseXml(rawResponse);
        checkSoapFault(doc, rawResponse);
        checkListaMensagemErro(doc);

        String protocolo = extractText(doc, "Protocolo");
        if (protocolo == null || protocolo.isBlank()) {
            throw new IllegalStateException("Salvador não retornou protocolo. Resposta: " + rawResponse);
        }
        return protocolo;
    }

    private int extrairSituacao(String rawResponse) {
        try {
            Document doc = parseXml(rawResponse);
            checkSoapFault(doc, rawResponse);
            String sit = extractText(doc, "Situacao");
            return sit != null ? Integer.parseInt(sit.trim()) : 0;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Não foi possível parsear situação do lote Salvador: {}", rawResponse);
            return 0;
        }
    }

    private String extrairMensagemErro(String rawResponse) {
        try {
            Document doc = parseXml(rawResponse);
            String msg = extractText(doc, "MensagemErro");
            return msg != null ? msg : rawResponse;
        } catch (Exception e) {
            return rawResponse;
        }
    }

    private SalvadorEmissaoResult parseNfseResponse(String rawResponse) {
        Document doc = parseXml(rawResponse);
        checkSoapFault(doc, rawResponse);
        checkListaMensagemErro(doc);

        String nfseNumber = extractText(doc, "Numero");
        String codigoVerificacao = extractText(doc, "CodigoVerificacao");

        if (nfseNumber == null || nfseNumber.isBlank()) {
            throw new IllegalStateException("Salvador não retornou número da NFS-e. Resposta: " + rawResponse);
        }
        log.info("NFS-e emitida pelo Salvador: numero={} codigoVerificacao={}", nfseNumber, codigoVerificacao);
        return new SalvadorEmissaoResult(nfseNumber, codigoVerificacao, rawResponse);
    }

    private Document parseXml(String xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            return dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao parsear XML Salvador: " + xml, e);
        }
    }

    private void checkSoapFault(Document doc, String rawResponse) {
        NodeList faults = doc.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault");
        if (faults.getLength() == 0) faults = doc.getElementsByTagName("Fault");
        if (faults.getLength() > 0) {
            throw new IllegalStateException("Salvador SOAP Fault: " + faults.item(0).getTextContent());
        }
    }

    private void checkListaMensagemErro(Document doc) {
        NodeList erros = doc.getElementsByTagNameNS("*", "MensagemErro");
        if (erros.getLength() > 0 && !erros.item(0).getTextContent().isBlank()) {
            throw new IllegalStateException("Salvador erro: " + erros.item(0).getTextContent());
        }
    }

    private String extractText(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagNameNS("*", tagName);
        if (nodes.getLength() > 0) return nodes.item(0).getTextContent().trim();
        return null;
    }

    private HttpClient buildHttpClient(byte[] pkcs12Bytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12Bytes), password.toCharArray());
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(ks, password.toCharArray());
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(kmf.getKeyManagers(), null, null);
            return HttpClient.newBuilder()
                    .sslContext(sslContext)
                    .version(HttpClient.Version.HTTP_1_1)
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao configurar mTLS para Salvador", e);
        }
    }
}
