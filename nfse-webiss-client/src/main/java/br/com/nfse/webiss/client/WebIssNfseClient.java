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
                .header("SOAPAction", "\"http://www.abrasf.org.br/nfse.xsd/GerarNfse\"")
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
            throw new IllegalStateException("Erro ao chamar WebISS GerarNfse: " + e.getMessage(), e);
        }

        return parseResponse(rawResponse, dadosXml);
    }

    private String buildSoapEnvelope(String cabecalhoXml, String dadosXml) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
               "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"" +
               " xmlns:e=\"http://www.abrasf.org.br/nfse.xsd\">" +
               "<soapenv:Header/>" +
               "<soapenv:Body>" +
               "<e:GerarNfse>" +
               "<nfseCabecMsg><![CDATA[" + cabecalhoXml + "]]></nfseCabecMsg>" +
               "<nfseDadosMsg><![CDATA[" + dadosXml + "]]></nfseDadosMsg>" +
               "</e:GerarNfse>" +
               "</soapenv:Body>" +
               "</soapenv:Envelope>";
    }

    private WebIssEmissaoResult parseResponse(String rawResponse, String xmlEnviado) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(rawResponse.getBytes(StandardCharsets.UTF_8)));

            // Check for SOAP Fault
            NodeList faults = doc.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Fault");
            if (faults.getLength() == 0) {
                faults = doc.getElementsByTagName("Fault");
            }
            if (faults.getLength() > 0) {
                String faultMsg = faults.item(0).getTextContent();
                throw new IllegalStateException("WebISS retornou SOAP Fault: " + faultMsg);
            }

            // Check for NFS-e error messages
            NodeList erros = doc.getElementsByTagNameNS("*", "MensagemErro");
            if (erros.getLength() > 0) {
                String erroMsg = erros.item(0).getTextContent();
                throw new IllegalStateException("WebISS retornou erro: " + erroMsg);
            }

            // Also check for ListaMensagemErro
            NodeList listaMensagens = doc.getElementsByTagNameNS("*", "ListaMensagemErro");
            if (listaMensagens.getLength() > 0 && !listaMensagens.item(0).getTextContent().isBlank()) {
                throw new IllegalStateException("WebISS retornou erros: " + listaMensagens.item(0).getTextContent());
            }

            String nfseNumber = extractText(doc, "Numero");
            String codigoVerificacao = extractText(doc, "CodigoVerificacao");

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
