package br.com.nfse.govbr.client;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;

import java.io.ByteArrayInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Enumeration;

/**
 * Creates a WebClient with mTLS configured for a specific tenant certificate.
 */
@Component
public class MtlsWebClientFactory {

    public WebClient createPublic() {
        return WebClient.builder().build();
    }

    public WebClient create(byte[] pkcs12Bytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12Bytes), password.toCharArray());

            Enumeration<String> aliases = ks.aliases();
            String alias = aliases.nextElement();
            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, password.toCharArray());
            X509Certificate[] certChain = {(X509Certificate) ks.getCertificate(alias)};

            SslContext sslContext = SslContextBuilder.forClient()
                    .keyManager(privateKey, certChain)
                    .build();

            HttpClient httpClient = HttpClient.create()
                    .secure(ssl -> ssl.sslContext(sslContext));

            return WebClient.builder()
                    .clientConnector(new ReactorClientHttpConnector(httpClient))
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao configurar mTLS para o cliente HTTP", e);
        }
    }
}
