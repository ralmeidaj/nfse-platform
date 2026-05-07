package br.com.nfse.saopaulo.client;

import br.com.nfse.core.port.SaoPauloNfsePort;
import br.com.nfse.saopaulo.xml.SaoPauloRpsXmlBuilder;
import br.com.nfse.saopaulo.xml.SaoPauloXmlSigningService;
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

/**
 * Integração NFS-e São Paulo (Nota Fiscal Paulistana).
 *
 * Endpoints:
 *   Envio lote (async): {wsBaseUrl}/lotenfeasync.asmx
 *   Consultas (sync):   {wsBaseUrl}/lotenfe.asmx
 *
 * Homologação e produção usam o mesmo host: https://nfews.prefeitura.sp.gov.br
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SaoPauloNfseClient implements SaoPauloNfsePort {

    private static final String PATH_ASYNC   = "/lotenfeasync.asmx";
    private static final String PATH_SYNC    = "/lotenfe.asmx";

    private static final String NS_ACTION    = "http://www.prefeitura.sp.gov.br/nfe/ws/lotenfe/";
    private static final String ACTION_ENVIAR    = NS_ACTION + "EnviarLoteRFSe";
    private static final String ACTION_SITUACAO  = NS_ACTION + "ConsultarSituacaoLoteRps";
    private static final String ACTION_CONSULTAR = NS_ACTION + "ConsultarNfsePorRps";

    private final SaoPauloRpsXmlBuilder xmlBuilder;
    private final SaoPauloXmlSigningService signingService;

    @Override
    public String emitirLote(Map<String, Object> payload, long rpsNumero,
                             byte[] certContent, String certPassword, String wsBaseUrl) {
        Document doc    = xmlBuilder.buildEnviarLoteRFSe(payload, rpsNumero);
        Document signed = signingService.sign(doc, certContent, certPassword);
        String dadosXml  = xmlBuilder.toXmlString(signed);
        String cabecalho = xmlBuilder.buildCabecalho();

        log.info("São Paulo EnviarLoteRFSe XML:\n{}", dadosXml);

        String soapBody    = buildSoap("tem:EnviarLoteRFSe", cabecalho, dadosXml);
        String rawResponse = post(wsBaseUrl + PATH_ASYNC, ACTION_ENVIAR, soapBody, certContent, certPassword);

        log.info("São Paulo EnviarLoteRFSe resposta: {}", rawResponse);
        return extrairProtocolo(rawResponse);
    }

    @Override
    public Optional<SaoPauloEmissaoResult> consultarNfse(String protocolo, long rpsNumero,
                                                          String cnpjPrestador, String inscricaoMunicipal,
                                                          byte[] certContent, String certPassword, String wsBaseUrl) {
        // 1. Verificar situação do lote
        String situacaoXml  = xmlBuilder.buildConsultarSituacaoLoteRps(protocolo, cnpjPrestador, inscricaoMunicipal);
        String cabecalho    = xmlBuilder.buildCabecalho();
        String soapSituacao = buildSoap("tem:ConsultarSituacaoLoteRps", cabecalho, situacaoXml);
        String situacaoResp = post(wsBaseUrl + PATH_SYNC, ACTION_SITUACAO, soapSituacao, certContent, certPassword);

        log.debug("São Paulo ConsultarSituacaoLoteRps resposta: {}", situacaoResp);
        int situacao = extrairSituacao(situacaoResp);

        // 1=Não recebido  2=Não processado  3=Processado c/ erro  4=Processado c/ sucesso
        if (situacao == 3) {
            throw new IllegalStateException("Lote São Paulo processado com erro: " + extrairMensagemErro(situacaoResp));
        }
        if (situacao != 4) {
            log.debug("Lote São Paulo ainda processando: protocolo={} situacao={}", protocolo, situacao);
            return Optional.empty();
        }

        // 2. Buscar NFS-e gerada
        String consultaXml  = xmlBuilder.buildConsultarNfsePorRps(rpsNumero, cnpjPrestador, inscricaoMunicipal);
        String soapConsulta = buildSoap("tem:ConsultarNfsePorRps", cabecalho, consultaXml);
        String consultaResp = post(wsBaseUrl + PATH_SYNC, ACTION_CONSULTAR, soapConsulta, certContent, certPassword);

        log.info("São Paulo ConsultarNfsePorRps resposta: {}", consultaResp);
        return Optional.of(parseNfseResponse(consultaResp));
    }

    // ── internals ────────────────────────────────────────────────────────────

    private String buildSoap(String method, String cabecalho, String dados) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
               "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"" +
               " xmlns:tem=\"http://www.prefeitura.sp.gov.br/nfe/ws/lotenfe/\">" +
               "<soapenv:Header/>" +
               "<soapenv:Body>" +
               "<" + method + ">" +
               "<tem:VersaoSchema>2</tem:VersaoSchema>" +
               "<tem:MensagemXML><![CDATA[" + dados + "]]></tem:MensagemXML>" +
               "</" + method + ">" +
               "</soapenv:Body>" +
               "</soapenv:Envelope>";
    }

    private String post(String url, String soapAction, String body, byte[] certContent, String certPassword) {
        try {
            HttpClient client   = buildHttpClient(certContent, certPassword);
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
                throw new IllegalStateException("São Paulo WS HTTP " + response.statusCode() + ": " + responseBody);
            }
            return responseBody;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao chamar São Paulo WS [" + url + "]: " + e.getMessage(), e);
        }
    }

    private String extrairProtocolo(String rawResponse) {
        Document doc = parseXml(rawResponse);
        checkSoapFault(doc, rawResponse);
        checkListaMensagemErro(doc);
        String protocolo = extractText(doc, "Protocolo");
        if (protocolo == null || protocolo.isBlank()) {
            // Tenta retorno da tag NumeroProtocolo (variação SP)
            protocolo = extractText(doc, "NumeroProtocolo");
        }
        if (protocolo == null || protocolo.isBlank()) {
            throw new IllegalStateException("São Paulo não retornou protocolo. Resposta: " + rawResponse);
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
            log.warn("Não foi possível parsear situação do lote São Paulo: {}", rawResponse);
            return 0;
        }
    }

    private String extrairMensagemErro(String rawResponse) {
        try {
            return extractText(parseXml(rawResponse), "MensagemErro");
        } catch (Exception e) {
            return rawResponse;
        }
    }

    private SaoPauloEmissaoResult parseNfseResponse(String rawResponse) {
        Document doc = parseXml(rawResponse);
        checkSoapFault(doc, rawResponse);
        checkListaMensagemErro(doc);

        String nfseNumber        = extractText(doc, "Numero");
        String codigoVerificacao = extractText(doc, "CodigoVerificacao");

        if (nfseNumber == null || nfseNumber.isBlank()) {
            throw new IllegalStateException("São Paulo não retornou número da NFS-e. Resposta: " + rawResponse);
        }
        log.info("NFS-e emitida por São Paulo: numero={}", nfseNumber);
        return new SaoPauloEmissaoResult(nfseNumber, codigoVerificacao, rawResponse);
    }

    private Document parseXml(String xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            return dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao parsear XML São Paulo: " + xml, e);
        }
    }

    private void checkSoapFault(Document doc, String rawResponse) {
        NodeList faults = doc.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault");
        if (faults.getLength() == 0) faults = doc.getElementsByTagName("Fault");
        if (faults.getLength() > 0) {
            throw new IllegalStateException("São Paulo SOAP Fault: " + faults.item(0).getTextContent());
        }
    }

    private void checkListaMensagemErro(Document doc) {
        NodeList erros = doc.getElementsByTagNameNS("*", "MensagemErro");
        if (erros.getLength() > 0 && !erros.item(0).getTextContent().isBlank()) {
            throw new IllegalStateException("São Paulo erro: " + erros.item(0).getTextContent());
        }
    }

    private String extractText(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagNameNS("*", tagName);
        return nodes.getLength() > 0 ? nodes.item(0).getTextContent().trim() : null;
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
            throw new IllegalStateException("Erro ao configurar TLS para São Paulo", e);
        }
    }
}
