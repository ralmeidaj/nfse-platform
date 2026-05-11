package br.com.nfse.webiss.xml;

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
public class WebIssXmlSigningService {

    public Document sign(Document doc, byte[] pkcs12Bytes, String password) {
        return sign(doc, "InfDeclaracaoPrestacaoServico", "Rps", pkcs12Bytes, password);
    }

    public Document signCancelamento(Document doc, byte[] pkcs12Bytes, String password) {
        return sign(doc, "InfPedidoCancelamento", "Pedido", pkcs12Bytes, password);
    }

    private Document sign(Document doc, String infElementName, String signatureParentName,
                          byte[] pkcs12Bytes, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pkcs12Bytes), password.toCharArray());
            String alias = ks.aliases().nextElement();

            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, password.toCharArray());
            X509Certificate cert = (X509Certificate) ks.getCertificate(alias);

            XMLSignatureFactory fac = XMLSignatureFactory.getInstance("DOM");

            Element infEl = (Element) doc.getDocumentElement()
                    .getElementsByTagNameNS("*", infElementName).item(0);
            if (infEl == null) {
                throw new IllegalStateException("Elemento " + infElementName + " não encontrado no XML");
            }
            String refUri = "#" + infEl.getAttribute("Id");
            infEl.setIdAttribute("Id", true);

            Reference ref = fac.newReference(
                    refUri,
                    fac.newDigestMethod(DigestMethod.SHA1, null),
                    List.of(fac.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null)),
                    null,
                    null
            );

            SignedInfo si = fac.newSignedInfo(
                    fac.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                    fac.newSignatureMethod(SignatureMethod.RSA_SHA1, null),
                    Collections.singletonList(ref)
            );

            KeyInfoFactory kif = fac.getKeyInfoFactory();
            X509Data x509Data = kif.newX509Data(Collections.singletonList(cert));
            KeyInfo ki = kif.newKeyInfo(Collections.singletonList(x509Data));

            Element sigParent;
            if (signatureParentName != null) {
                sigParent = (Element) doc.getDocumentElement()
                        .getElementsByTagNameNS("*", signatureParentName).item(0);
            } else {
                sigParent = doc.getDocumentElement();
            }

            DOMSignContext dsc = new DOMSignContext(privateKey, sigParent);
            fac.newXMLSignature(si, ki).sign(dsc);

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao assinar XML WebISS com certificado digital", e);
        }
    }
}
