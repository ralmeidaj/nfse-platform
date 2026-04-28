package br.com.nfse.govbr.xml;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Builds the DPS (Declaração de Prestação de Serviço) XML for NFS-e Nacional ABRASF.
 * Schema: https://www.nfse.gov.br/images/arquivos/documentos/DPS_v1.00.xsd
 */
@Component
public class AbrasafXmlBuilder {

    private static final String NS_DPS = "http://www.sped.fazenda.gov.br/nfse/v1_00";
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public Document buildDps(Map<String, Object> payload) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            DocumentBuilder db = dbf.newDocumentBuilder();
            Document doc = db.newDocument();

            Element dps = doc.createElementNS(NS_DPS, "DPS");
            dps.setAttribute("xmlns", NS_DPS);
            doc.appendChild(dps);

            addInfDps(doc, dps, payload);

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao construir XML DPS", e);
        }
    }

    public String toXmlString(Document doc) {
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            Transformer transformer = tf.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");

            StringWriter sw = new StringWriter();
            transformer.transform(new DOMSource(doc), new StreamResult(sw));
            return sw.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao serializar XML", e);
        }
    }

    @SuppressWarnings("unchecked")
    private void addInfDps(Document doc, Element dps, Map<String, Object> payload) {
        Element infDps = createElement(doc, dps, "infDPS");
        infDps.setAttribute("Id", "DPS" + System.currentTimeMillis());
        infDps.setAttribute("versao", "1.00");

        addText(doc, infDps, "dhEmi", LocalDateTime.now().format(DT_FMT));
        addText(doc, infDps, "verAplic", "nfse-platform-1.0");
        addText(doc, infDps, "ambI", "2"); // 1=Produção, 2=Homologação

        // Emitente (prestador)
        Map<String, Object> prestador = (Map<String, Object>) payload.get("prestador");
        if (prestador != null) {
            Element emit = createElement(doc, infDps, "emit");
            addText(doc, emit, "CNPJ", (String) prestador.get("cnpj"));
            addText(doc, emit, "xNome", (String) prestador.get("razaoSocial"));
            addText(doc, emit, "xFant", (String) prestador.getOrDefault("nomeFantasia", ""));
        }

        // Tomador
        Map<String, Object> tomador = (Map<String, Object>) payload.get("tomador");
        if (tomador != null) {
            Element toma = createElement(doc, infDps, "toma");
            String cnpj = (String) tomador.get("cnpj");
            String cpf  = (String) tomador.get("cpf");
            if (cnpj != null) addText(doc, toma, "CNPJ", cnpj);
            else if (cpf != null) addText(doc, toma, "CPF", cpf);
            addText(doc, toma, "xNome", (String) tomador.get("razaoSocial"));
        }

        // Serviço
        Map<String, Object> servico = (Map<String, Object>) payload.get("servico");
        if (servico != null) {
            Element serv = createElement(doc, infDps, "serv");
            addText(doc, serv, "xDescServ", (String) servico.get("discriminacao"));
            Element codServ = createElement(doc, serv, "codServ");
            addText(doc, codServ, "cServ", (String) servico.get("codigoServico"));
            addText(doc, codServ, "cMunFG", (String) servico.get("codigoMunicipioIncidencia"));

            Element valores = createElement(doc, infDps, "valores");
            addText(doc, valores, "vServPrest",
                    new BigDecimal(servico.get("valorServicos").toString()).toPlainString());
            addText(doc, valores, "vDeducao", "0.00");
            addText(doc, valores, "tribMun",
                    new BigDecimal(servico.get("aliquota").toString()).toPlainString());
        }
    }

    public String buildCancelamento(String nfseNumber, String cnpjPrestador, String motivo) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().newDocument();

            Element cancel = doc.createElementNS(NS_DPS, "pedidoCancelamentoNfse");
            cancel.setAttribute("xmlns", NS_DPS);
            doc.appendChild(cancel);

            Element infCancel = doc.createElementNS(NS_DPS, "infPedidoCancelamento");
            infCancel.setAttribute("Id", "CANCEL" + System.currentTimeMillis());
            cancel.appendChild(infCancel);

            Element ident = doc.createElementNS(NS_DPS, "identificacaoNfse");
            infCancel.appendChild(ident);
            addText(doc, ident, "numero", nfseNumber);
            addText(doc, ident, "cnpj", cnpjPrestador);
            addText(doc, infCancel, "codigoCancelamento", "1");
            addText(doc, infCancel, "descricaoCancelamento", motivo);

            return toXmlString(doc);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao construir XML de cancelamento", e);
        }
    }

    public Document parseXml(String xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            return dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao fazer parse do XML", e);
        }
    }

    private Element createElement(Document doc, Element parent, String name) {
        Element el = doc.createElementNS(NS_DPS, name);
        parent.appendChild(el);
        return el;
    }

    private void addText(Document doc, Element parent, String name, String value) {
        Element el = doc.createElementNS(NS_DPS, name);
        el.setTextContent(value);
        parent.appendChild(el);
    }
}
