package br.com.nfse.salvador.xml;

import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.crypto.dsig.*;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.keyinfo.X509Data;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import java.io.ByteArrayInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.List;

@Service
public class SalvadorXmlSigningService {

    // Salvador usa RSA-SHA1 (ABRASF v1), diferente do SHA-256 do Portal Nacional
    private static final String RSA_SHA1     = "http://www.w3.org/2000/09/xmldsig#rsa-sha1";
    private static final String SHA1_DIGEST  = "http://www.w3.org/2000/09/xmldsig#sha1";

    public Document sign(Document doc, byte[] pkcs12Bytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12Bytes), password.toCharArray());
            String alias = ks.aliases().nextElement();

            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, password.toCharArray());
            X509Certificate cert  = (X509Certificate) ks.getCertificate(alias);

            XMLSignatureFactory fac = XMLSignatureFactory.getInstance("DOM");

            Element infRps = (Element) doc.getDocumentElement()
                    .getElementsByTagNameNS("*", "InfRps").item(0);
            if (infRps == null) {
                throw new IllegalStateException("Elemento InfRps não encontrado no XML Salvador");
            }
            String refUri = "#" + infRps.getAttribute("Id");
            infRps.setIdAttribute("Id", true);

            Reference ref = fac.newReference(
                    refUri,
                    fac.newDigestMethod(SHA1_DIGEST, null),
                    List.of(fac.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null)),
                    null,
                    null
            );

            SignedInfo si = fac.newSignedInfo(
                    fac.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                    fac.newSignatureMethod(RSA_SHA1, null),
                    Collections.singletonList(ref)
            );

            KeyInfoFactory kif   = fac.getKeyInfoFactory();
            X509Data x509Data    = kif.newX509Data(Collections.singletonList(cert));
            KeyInfo ki           = kif.newKeyInfo(Collections.singletonList(x509Data));

            DOMSignContext dsc = new DOMSignContext(privateKey, doc.getDocumentElement());
            fac.newXMLSignature(si, ki).sign(dsc);

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao assinar XML Salvador com certificado digital", e);
        }
    }
}
