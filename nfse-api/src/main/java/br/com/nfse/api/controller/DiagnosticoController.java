package br.com.nfse.api.controller;

import br.com.nfse.persistence.service.CertificateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyStore;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/diagnostico")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Diagnóstico", description = "Endpoints de diagnóstico da integração gov.br")
public class DiagnosticoController {

    private final CertificateService certificateService;

    @Value("${nfse.govbr.url.homologacao:https://sefin.producaorestrita.nfse.gov.br/SefinNacional}")
    private String urlHomologacao;

    @Value("${nfse.govbr.url.producao:https://sefin.nfse.gov.br/SefinNacional}")
    private String urlProducao;

    @Operation(summary = "Sonda endpoints SEFIN para descobrir TTN de um município")
    @GetMapping("/sefin/{tenantId}/municipio/{codigoMunicipio}")
    public Map<String, Object> probeSeFinMunicipio(
            @PathVariable UUID tenantId,
            @PathVariable String codigoMunicipio,
            @RequestParam(defaultValue = "HOMOLOGACAO") String ambiente
    ) {
        String baseUrl = "PRODUCAO".equalsIgnoreCase(ambiente) ? urlProducao : urlHomologacao;

        byte[] cert = certificateService.getDecryptedCertificateContent(tenantId);
        String pass = certificateService.getDecryptedCertificatePassword(tenantId);

        String adnBase = baseUrl.contains("producaorestrita")
                ? "https://adn.producaorestrita.nfse.gov.br"
                : "https://adn.nfse.gov.br";

        String[] candidates = {
            // SEFIN
            baseUrl + "/municipios/" + codigoMunicipio,
            baseUrl + "/codigos-tributacao-nacional",
            baseUrl + "/codigos-tributacao-nacional/" + codigoMunicipio,
            baseUrl + "/ttn/" + codigoMunicipio,
            // ADN
            adnBase + "/municipios/" + codigoMunicipio,
            adnBase + "/municipios/" + codigoMunicipio + "/codigos",
            adnBase + "/municipios/" + codigoMunicipio + "/ttn",
            adnBase + "/municipios/" + codigoMunicipio + "/servicos",
            adnBase + "/codigos-tributacao-nacional",
            adnBase + "/codigos-tributacao-nacional/" + codigoMunicipio,
            adnBase + "/ttn/" + codigoMunicipio,
            adnBase + "/codigos",
            adnBase + "/municipios",
        };

        HttpClient client = buildMtlsClient(cert, pass);
        Map<String, Object> results = new LinkedHashMap<>();
        for (String url : candidates) {
            results.put(url, get(client, url));
        }
        return results;
    }

    @Operation(summary = "Sonda endpoint SEFIN público (sem mTLS)")
    @GetMapping("/sefin/publico")
    public Map<String, Object> probeSeFinPublico(@RequestParam String url) {
        HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        return Map.of(url, get(client, url));
    }

    private HttpClient buildMtlsClient(byte[] certBytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(certBytes), password.toCharArray());
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(ks, password.toCharArray());
            SSLContext ssl = SSLContext.getInstance("TLS");
            ssl.init(kmf.getKeyManagers(), null, null);
            return HttpClient.newBuilder()
                    .sslContext(ssl)
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao configurar mTLS", e);
        }
    }

    private Map<String, Object> get(HttpClient client, String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            return Map.of("status", resp.statusCode(), "body", resp.body());
        } catch (Exception e) {
            return Map.of("status", "ERROR", "message", e.getMessage());
        }
    }
}
