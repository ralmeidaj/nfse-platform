package br.com.nfse.govbr.xml;

import org.springframework.stereotype.Service;
import org.w3c.dom.Document;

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

/**
 * Signs a DOM Document using XMLDSig (RSA-SHA256) with the tenant's PKCS12 certificate.
 */
@Service
public class XmlSigningService {

    public Document sign(Document doc, byte[] pkcs12Bytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12Bytes), password.toCharArray());
            String alias = ks.aliases().nextElement();

            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, password.toCharArray());
            X509Certificate cert = (X509Certificate) ks.getCertificate(alias);

            XMLSignatureFactory fac = XMLSignatureFactory.getInstance("DOM");

            // Register the Id attribute so getElementById() can resolve the reference
            org.w3c.dom.Element infDpsEl = (org.w3c.dom.Element) doc.getDocumentElement()
                    .getElementsByTagNameNS("*", "infDPS").item(0);
            String refUri = "#" + infDpsEl.getAttribute("Id");
            infDpsEl.setIdAttribute("Id", true);

            Reference ref = fac.newReference(
                    refUri,
                    fac.newDigestMethod(DigestMethod.SHA256, null),
                    List.of(fac.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null)),
                    null,
                    null
            );

            SignedInfo si = fac.newSignedInfo(
                    fac.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                    fac.newSignatureMethod("http://www.w3.org/2001/04/xmldsig-more#rsa-sha256", null),
                    Collections.singletonList(ref)
            );

            KeyInfoFactory kif = fac.getKeyInfoFactory();
            X509Data x509Data = kif.newX509Data(Collections.singletonList(cert));
            KeyInfo ki = kif.newKeyInfo(Collections.singletonList(x509Data));

            DOMSignContext dsc = new DOMSignContext(privateKey, doc.getDocumentElement());
            fac.newXMLSignature(si, ki).sign(dsc);

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao assinar XML com certificado digital", e);
        }
    }
}
