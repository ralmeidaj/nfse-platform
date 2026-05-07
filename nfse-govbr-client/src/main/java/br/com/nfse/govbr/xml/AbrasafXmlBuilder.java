package br.com.nfse.govbr.xml;

import lombok.extern.slf4j.Slf4j;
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
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Slf4j
public class AbrasafXmlBuilder {

    private static final String NS = "http://www.sped.fazenda.gov.br/nfse";
    private static final DateTimeFormatter DT_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX").withZone(ZoneId.of("America/Sao_Paulo"));

    private static final AtomicLong SEQ = new AtomicLong(1);

    public Document buildDps(Map<String, Object> payload, String ambiente) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            DocumentBuilder db = dbf.newDocumentBuilder();
            Document doc = db.newDocument();

            Element dps = doc.createElementNS(NS, "DPS");
            dps.setAttribute("versao", "1.00");
            doc.appendChild(dps);

            addInfDps(doc, dps, payload, ambiente);
            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao construir XML DPS", e);
        }
    }

    @SuppressWarnings("unchecked")
    private void addInfDps(Document doc, Element dps, Map<String, Object> payload, String ambiente) {
        Map<String, Object> prestador = (Map<String, Object>) payload.get("prestador");
        Map<String, Object> tomador   = (Map<String, Object>) payload.get("tomador");
        Map<String, Object> servico   = (Map<String, Object>) payload.get("servico");

        long seq = SEQ.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();

        // TSIdDPS pattern: DPS[0-9]{42} = 45 chars total
        // Format: DPS + cLocEmi(7) + tipoInscricao(1) + inscricaoFederal(14) + serie(5) + nDPS(15)
        String cLocEmi = prestador != null ? String.format("%7s", (String) prestador.get("codigoMunicipio")).replace(' ', '0') : "0000000";
        String cnpjPrest = prestador != null ? ((String) prestador.get("cnpj")).replaceAll("[^0-9]", "") : "00000000000000";
        // TSNumDPS rejects leading zeros; TSIdDPS requires exactly 15 digits for nDPS slot.
        // Offset by 10^14 so seq=1 → "100000000000001" (15 digits, no leading zero).
        String serieXml = String.format("%05d", 1);                       // "00001"
        String nDpsXml  = String.valueOf(100_000_000_000_000L + seq);     // "100000000000001"
        // tipoInscricao: 1=CPF, 2=CNPJ  (NFS-e Nacional convention)
        String tipoInsc = "2";
        String idDps = "DPS" + cLocEmi + tipoInsc + cnpjPrest + serieXml + nDpsXml;

        // infDPS has only Id attribute — tpAmb is a child element, not an attribute
        Element infDps = doc.createElementNS(NS, "infDPS");
        infDps.setAttribute("Id", idDps);
        dps.appendChild(infDps);

        // Exact XSD sequence order (based on official schema examples)
        addText(doc, infDps, "tpAmb", "PRODUCAO".equalsIgnoreCase(ambiente) ? "1" : "2");

        addText(doc, infDps, "dhEmi", DT_FMT.format(now.atZone(ZoneId.of("America/Sao_Paulo"))));
        addText(doc, infDps, "verAplic", "nfse-platform-1.0");
        addText(doc, infDps, "serie", serieXml);
        addText(doc, infDps, "nDPS", nDpsXml);
        // dCompet is a full date (YYYY-MM-DD), not just YYYY-MM
        addText(doc, infDps, "dCompet", now.toLocalDate().toString());
        addText(doc, infDps, "tpEmit", "1"); // 1=Prestador
        addText(doc, infDps, "cLocEmi", cLocEmi);

        // <prest>
        if (prestador != null) {
            Element prest = createElement(doc, infDps, "prest");
            addText(doc, prest, "CNPJ", (String) prestador.get("cnpj"));
            Element regTrib = createElement(doc, prest, "regTrib");
            String opSimpNac  = prestador.getOrDefault("opSimpNac",  "1").toString();
            String regEspTrib = prestador.getOrDefault("regEspTrib", "0").toString();
            addText(doc, regTrib, "opSimpNac",  opSimpNac);
            addText(doc, regTrib, "regEspTrib", regEspTrib);
        }

        // <toma>
        if (tomador != null) {
            Element toma = createElement(doc, infDps, "toma");
            String cnpj = (String) tomador.get("cnpj");
            String cpf  = (String) tomador.get("cpf");
            if (cnpj != null && !cnpj.isBlank()) addText(doc, toma, "CNPJ", cnpj);
            else if (cpf != null && !cpf.isBlank()) addText(doc, toma, "CPF", cpf);
            addText(doc, toma, "xNome", (String) tomador.get("razaoSocial"));
            String email = (String) tomador.get("email");
            if (email != null && !email.isBlank()) addText(doc, toma, "email", email);
        }

        // <serv>
        if (servico != null) {
            Element serv = createElement(doc, infDps, "serv");

            Element locPrest = createElement(doc, serv, "locPrest");
            addText(doc, locPrest, "cLocPrestacao", (String) servico.get("codigoMunicipioIncidencia"));

            Element cServ = createElement(doc, serv, "cServ");
            addText(doc, cServ, "cTribNac", normalizeTribNac((String) servico.get("codigoServico")));
            addText(doc, cServ, "xDescServ", (String) servico.get("discriminacao"));
        }

        // <valores>
        if (servico != null) {
            BigDecimal vServ = new BigDecimal(servico.get("valorServicos").toString())
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal aliq = new BigDecimal(servico.get("aliquota").toString())
                    .setScale(2, RoundingMode.HALF_UP);
            Element valores = createElement(doc, infDps, "valores");

            Element vServPrest = createElement(doc, valores, "vServPrest");
            addText(doc, vServPrest, "vServ", vServ.toPlainString());

            String regEspTrib = prestador != null ? prestador.getOrDefault("regEspTrib", "0").toString() : "0";
            Element trib = createElement(doc, valores, "trib");
            Element tribMun = createElement(doc, trib, "tribMun");
            addText(doc, tribMun, "tribISSQN", "1");
            addText(doc, tribMun, "tpRetISSQN", "1");
            if ("0".equals(regEspTrib)) {
                addText(doc, tribMun, "pAliq", aliq.toPlainString());
            }

            Element tribFed = createElement(doc, trib, "tribFed");
            Element piscofins = createElement(doc, tribFed, "piscofins");
            addText(doc, piscofins, "CST", "07"); // Simples Nacional - sem incidência PIS/COFINS

            Element totTrib = createElement(doc, trib, "totTrib");
            Element vTotTrib = createElement(doc, totTrib, "vTotTrib");
            addText(doc, vTotTrib, "vTotTribFed", "0.00");
            addText(doc, vTotTrib, "vTotTribEst", "0.00");
            addText(doc, vTotTrib, "vTotTribMun", "0.00");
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

    public String buildCancelamento(String nfseNumber, String cnpjPrestador, String motivo) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().newDocument();

            Element cancel = doc.createElementNS(NS, "pedidoCancelamentoNfse");
            cancel.setAttribute("xmlns", NS);
            doc.appendChild(cancel);

            Element infCancel = doc.createElementNS(NS, "infPedidoCancelamento");
            infCancel.setAttribute("Id", "CANCEL" + System.currentTimeMillis());
            cancel.appendChild(infCancel);

            Element ident = doc.createElementNS(NS, "identificacaoNfse");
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

    /** Converts LC 116/2003 codes to 6-digit cTribNac. "01.08" → "010801", "010902" → "010902". */
    private String normalizeTribNac(String codigo) {
        if (codigo == null) return "010101";
        String digits = codigo.replaceAll("[^0-9]", "");
        if (digits.length() == 6) return digits;
        if (digits.length() == 4) return digits + "01"; // "0108" → "010801" (sub-item 01)
        if (digits.length() < 4) return (digits + "0000").substring(0, 4) + "01";
        return digits.substring(0, 4) + "01";
    }

    private Element createElement(Document doc, Element parent, String name) {
        Element el = doc.createElementNS(NS, name);
        parent.appendChild(el);
        return el;
    }

    private void addText(Document doc, Element parent, String name, String value) {
        Element el = doc.createElementNS(NS, name);
        el.setTextContent(value != null ? value : "");
        parent.appendChild(el);
    }
}
