package br.com.nfse.webiss.client;

import br.com.nfse.core.port.WebIssNfsePort;
import br.com.nfse.webiss.xml.WebIssRpsXmlBuilder;
import br.com.nfse.webiss.xml.WebIssXmlSigningService;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class WebIssNfseClient implements WebIssNfsePort {

    private final WebIssRpsXmlBuilder xmlBuilder;
    private final WebIssXmlSigningService signingService;

    @Override
    public WebIssEmissaoResult emitir(Map<String, Object> payload, long rpsNumero,
                                     byte[] certContent, String certPassword, String wsUrl) {
        Document doc = xmlBuilder.buildGerarNfseEnvio(payload, rpsNumero);
        Document signed = signingService.sign(doc, certContent, certPassword);
        String dadosXml = xmlBuilder.toXmlString(signed);
        String cabecalhoXml = xmlBuilder.buildCabecalho();

        log.info("WebISS GerarNfse XML:\n{}", dadosXml);

        String soapBody = buildSoapEnvelope(cabecalhoXml, dadosXml);

        HttpClient httpClient = buildHttpClient(certContent, certPassword);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(wsUrl))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "\"http://nfse.abrasf.org.br/GerarNfse\"")
                .version(HttpClient.Version.HTTP_1_1)
                .POST(HttpRequest.BodyPublishers.ofString(soapBody, StandardCharsets.UTF_8))
                .build();

        String rawResponse;
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            rawResponse = response.body();
            log.info("WebISS resposta HTTP {}: {}", response.statusCode(), rawResponse);

            if (response.statusCode() >= 400) {
                throw new IllegalStateException("WebISS retornou HTTP " + response.statusCode() + ": " + rawResponse);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(buildConnectionError(wsUrl, e), e);
        }

        return parseResponse(rawResponse, dadosXml);
    }

    @Override
    public WebIssCancelamentoResult cancelar(String nfseNumber, String cnpj, String inscricaoMunicipal,
                                             String codigoMunicipio, byte[] certContent,
                                             String certPassword, String wsUrl) {
        Document doc = xmlBuilder.buildCancelarNfseEnvio(nfseNumber, cnpj, inscricaoMunicipal, codigoMunicipio);
        Document signed = signingService.signCancelamento(doc, certContent, certPassword);
        String dadosXml = xmlBuilder.toXmlString(signed);
        String cabecalhoXml = xmlBuilder.buildCabecalho();

        log.info("WebISS CancelarNfse XML:\n{}", dadosXml);

        String soapBody = buildCancelSoapEnvelope(cabecalhoXml, dadosXml);
        HttpClient httpClient = buildHttpClient(certContent, certPassword);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(wsUrl))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "\"http://nfse.abrasf.org.br/CancelarNfse\"")
                .version(HttpClient.Version.HTTP_1_1)
                .POST(HttpRequest.BodyPublishers.ofString(soapBody, StandardCharsets.UTF_8))
                .build();

        String rawResponse;
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            rawResponse = response.body();
            log.info("WebISS CancelarNfse resposta HTTP {}: {}", response.statusCode(), rawResponse);
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("WebISS cancelamento retornou HTTP " + response.statusCode() + ": " + rawResponse);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(buildConnectionError(wsUrl, e), e);
        }

        parseCancelResponse(rawResponse);
        return new WebIssCancelamentoResult(dadosXml, rawResponse);
    }

    private void parseCancelResponse(String rawResponse) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document soapDoc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(rawResponse.getBytes(StandardCharsets.UTF_8)));

            NodeList faults = soapDoc.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault");
            if (faults.getLength() == 0) faults = soapDoc.getElementsByTagName("Fault");
            if (faults.getLength() > 0) {
                throw new IllegalStateException("WebISS cancelamento SOAP Fault: " + faults.item(0).getTextContent());
            }

            NodeList outputNodes = soapDoc.getElementsByTagName("outputXML");
            if (outputNodes.getLength() == 0) return;

            String innerXml = outputNodes.item(0).getTextContent().trim();
            if (innerXml.isBlank()) return;

            Document innerDoc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(innerXml.getBytes(StandardCharsets.UTF_8)));

            NodeList mensagens = innerDoc.getElementsByTagNameNS("*", "MensagemRetorno");
            if (mensagens.getLength() > 0) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < mensagens.getLength(); i++) {
                    org.w3c.dom.Element msg = (org.w3c.dom.Element) mensagens.item(i);
                    NodeList cod = msg.getElementsByTagNameNS("*", "Codigo");
                    NodeList txt = msg.getElementsByTagNameNS("*", "Mensagem");
                    if (cod.getLength() > 0) sb.append(cod.item(0).getTextContent()).append(": ");
                    if (txt.getLength() > 0) sb.append(txt.item(0).getTextContent()).append(" | ");
                }
                throw new IllegalStateException("WebISS cancelamento: " + sb.toString().trim());
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao parsear resposta cancelamento WebISS: " + rawResponse, e);
        }
    }

    private String buildSoapEnvelope(String cabecalhoXml, String dadosXml) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
               "<soap:Envelope xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"" +
               " xmlns:xsd=\"http://www.w3.org/2001/XMLSchema\"" +
               " xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">" +
               "<soap:Body>" +
               "<GerarNfseRequest xmlns=\"http://nfse.abrasf.org.br\">" +
               "<nfseCabecMsg xmlns=\"\"><![CDATA[" + cabecalhoXml + "]]></nfseCabecMsg>" +
               "<nfseDadosMsg xmlns=\"\"><![CDATA[" + dadosXml + "]]></nfseDadosMsg>" +
               "</GerarNfseRequest>" +
               "</soap:Body>" +
               "</soap:Envelope>";
    }

    private String buildCancelSoapEnvelope(String cabecalhoXml, String dadosXml) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
               "<soap:Envelope xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"" +
               " xmlns:xsd=\"http://www.w3.org/2001/XMLSchema\"" +
               " xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">" +
               "<soap:Body>" +
               "<CancelarNfseRequest xmlns=\"http://nfse.abrasf.org.br\">" +
               "<nfseCabecMsg xmlns=\"\"><![CDATA[" + cabecalhoXml + "]]></nfseCabecMsg>" +
               "<nfseDadosMsg xmlns=\"\"><![CDATA[" + dadosXml + "]]></nfseDadosMsg>" +
               "</CancelarNfseRequest>" +
               "</soap:Body>" +
               "</soap:Envelope>";
    }

    private WebIssEmissaoResult parseResponse(String rawResponse, String xmlEnviado) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);

            // Parse outer SOAP envelope
            Document soapDoc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(rawResponse.getBytes(StandardCharsets.UTF_8)));

            NodeList faults = soapDoc.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault");
            if (faults.getLength() == 0) faults = soapDoc.getElementsByTagName("Fault");
            if (faults.getLength() > 0) {
                throw new IllegalStateException("WebISS retornou SOAP Fault: " + faults.item(0).getTextContent());
            }

            // WebISS wraps the NFS-e XML as escaped text inside <outputXML> — parse it as a second document
            NodeList outputNodes = soapDoc.getElementsByTagName("outputXML");
            if (outputNodes.getLength() == 0) {
                throw new IllegalStateException("WebISS não retornou outputXML. Resposta: " + rawResponse);
            }
            String innerXml = outputNodes.item(0).getTextContent().trim();

            Document innerDoc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(innerXml.getBytes(StandardCharsets.UTF_8)));

            // Check for business error messages (ListaMensagemRetorno/MensagemRetorno)
            NodeList mensagens = innerDoc.getElementsByTagNameNS("*", "MensagemRetorno");
            if (mensagens.getLength() > 0) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < mensagens.getLength(); i++) {
                    org.w3c.dom.Element msg = (org.w3c.dom.Element) mensagens.item(i);
                    NodeList cod = msg.getElementsByTagNameNS("*", "Codigo");
                    NodeList txt = msg.getElementsByTagNameNS("*", "Mensagem");
                    if (cod.getLength() > 0) sb.append(cod.item(0).getTextContent()).append(": ");
                    if (txt.getLength() > 0) sb.append(txt.item(0).getTextContent()).append(" | ");
                }
                throw new IllegalStateException("WebISS: " + sb.toString().trim());
            }

            // Success path: extract NFS-e number from inner document
            String nfseNumber = extractText(innerDoc, "Numero");
            String codigoVerificacao = extractText(innerDoc, "CodigoVerificacao");

            if (nfseNumber == null || nfseNumber.isBlank()) {
                throw new IllegalStateException("WebISS não retornou número da NFS-e. Resposta: " + rawResponse);
            }

            log.info("NFS-e emitida pelo WebISS: numero={} codigoVerificacao={}", nfseNumber, codigoVerificacao);
            return new WebIssEmissaoResult(nfseNumber, codigoVerificacao, xmlEnviado, rawResponse);

        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao parsear resposta WebISS: " + rawResponse, e);
        }
    }

    private static String buildConnectionError(String wsUrl, Throwable e) {
        Throwable root = e;
        while (root.getCause() != null) root = root.getCause();
        String detail = root.getMessage() != null ? root.getMessage() : root.getClass().getSimpleName();
        return "Erro ao conectar ao WebISS [" + wsUrl + "]: " + detail
                + " (" + root.getClass().getSimpleName() + ")";
    }

    private String extractText(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagNameNS("*", tagName);
        if (nodes.getLength() > 0) {
            return nodes.item(0).getTextContent().trim();
        }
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
            throw new IllegalStateException("Erro ao configurar mTLS para WebISS", e);
        }
    }
}
