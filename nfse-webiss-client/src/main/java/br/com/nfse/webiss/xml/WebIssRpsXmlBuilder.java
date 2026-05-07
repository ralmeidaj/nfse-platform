package br.com.nfse.webiss.xml;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Component
@Slf4j
public class WebIssRpsXmlBuilder {

    private static final String NS = "http://www.abrasf.org.br/nfse.xsd";

    public Document buildGerarNfseEnvio(Map<String, Object> payload, long rpsNumero) {
        try {
            var dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            var doc = dbf.newDocumentBuilder().newDocument();

            Element root = doc.createElementNS(NS, "GerarNfseEnvio");
            doc.appendChild(root);

            Element rps = createElement(doc, root, "Rps");
            addInfDeclaracao(doc, rps, payload, rpsNumero);

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao construir XML RPS WebISS", e);
        }
    }

    @SuppressWarnings("unchecked")
    private void addInfDeclaracao(Document doc, Element rps, Map<String, Object> payload, long rpsNumero) {
        Map<String, Object> prestador = (Map<String, Object>) payload.get("prestador");
        Map<String, Object> tomador   = (Map<String, Object>) payload.get("tomador");
        Map<String, Object> servico   = (Map<String, Object>) payload.get("servico");

        String today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        String cnpjPrest = prestador != null ? clean((String) prestador.get("cnpj")) : "";
        String rpsId = "RPS" + rpsNumero;

        Element inf = createElement(doc, rps, "InfDeclaracaoPrestacaoServico");
        inf.setAttribute("Id", rpsId);

        // <Rps>
        Element rpsEl = createElement(doc, inf, "Rps");
        Element idRps = createElement(doc, rpsEl, "IdentificacaoRps");
        addText(doc, idRps, "Numero", String.valueOf(rpsNumero));
        addText(doc, idRps, "Serie", "RPS");
        addText(doc, idRps, "Tipo", "1");
        addText(doc, rpsEl, "DataEmissao", today);
        addText(doc, rpsEl, "Status", "1");

        addText(doc, inf, "Competencia", today);

        // <Servico>
        if (servico != null) {
            BigDecimal vServ = new BigDecimal(servico.get("valorServicos").toString()).setScale(2, RoundingMode.HALF_UP);
            String codigoServico = normalizeItemListaServico((String) servico.get("codigoServico"));
            String discriminacao = (String) servico.get("discriminacao");
            String codMun = (String) servico.getOrDefault("codigoMunicipioIncidencia",
                    prestador != null ? (String) prestador.get("codigoMunicipio") : "");
            String opSimpNac = prestador != null ? prestador.getOrDefault("opSimpNac", "1").toString() : "1";

            Element serv = createElement(doc, inf, "Servico");
            Element valores = createElement(doc, serv, "Valores");
            addText(doc, valores, "ValorServicos", vServ.toPlainString());
            addText(doc, valores, "IssRetido", "2"); // 2=Não retido

            // MEI (opSimpNac=3) e regimes especiais não informam alíquota
            String regEspTrib = prestador != null ? prestador.getOrDefault("regEspTrib", "0").toString() : "0";
            if ("0".equals(regEspTrib)) {
                BigDecimal aliq = new BigDecimal(servico.get("aliquota").toString()).setScale(2, RoundingMode.HALF_UP);
                addText(doc, valores, "Aliquota", aliq.toPlainString());
            }

            addText(doc, serv, "ItemListaServico", codigoServico);
            addText(doc, serv, "CodigoTributacaoMunicipio", codigoServico.replace(".", ""));
            addText(doc, serv, "Discriminacao", discriminacao);
            addText(doc, serv, "CodigoMunicipio", codMun);

            // OptanteSimplesNacional: MEI e Simples=1, Não optante=2
            String optante = "2".equals(opSimpNac) ? "2" : "1";
            addText(doc, inf, "OptanteSimplesNacional", optante);
        }

        // <Prestador>
        if (prestador != null) {
            Element prest = createElement(doc, inf, "Prestador");
            Element cpfCnpj = createElement(doc, prest, "CpfCnpj");
            addText(doc, cpfCnpj, "Cnpj", cnpjPrest);
            String inscMun = (String) prestador.get("inscricaoMunicipal");
            if (inscMun != null && !inscMun.isBlank()) {
                addText(doc, prest, "InscricaoMunicipal", inscMun);
            }
        }

        // <Tomador>
        if (tomador != null) {
            Element toma = createElement(doc, inf, "Tomador");
            String cnpjTom = clean((String) tomador.get("cnpj"));
            String cpfTom  = clean((String) tomador.get("cpf"));
            if (!cnpjTom.isEmpty() || !cpfTom.isEmpty()) {
                Element idTom = createElement(doc, toma, "IdentificacaoTomador");
                Element cpfCnpjTom = createElement(doc, idTom, "CpfCnpj");
                if (!cnpjTom.isEmpty()) addText(doc, cpfCnpjTom, "Cnpj", cnpjTom);
                else addText(doc, cpfCnpjTom, "Cpf", cpfTom);
            }
            addText(doc, toma, "RazaoSocial", (String) tomador.getOrDefault("razaoSocial", ""));

            // Endereço (opcional — usa campos do tomador se disponíveis)
            String cep = (String) tomador.get("cep");
            if (cep != null && !cep.isBlank()) {
                Element end = createElement(doc, toma, "Endereco");
                addText(doc, end, "Logradouro",     (String) tomador.getOrDefault("logradouro", ""));
                addText(doc, end, "Numero",         (String) tomador.getOrDefault("numero", "S/N"));
                addText(doc, end, "Bairro",         (String) tomador.getOrDefault("bairro", ""));
                addText(doc, end, "CodigoMunicipio",(String) tomador.getOrDefault("codigoMunicipio", ""));
                addText(doc, end, "Uf",             (String) tomador.getOrDefault("uf", ""));
                addText(doc, end, "Cep",            clean(cep));
            }

            String email = (String) tomador.get("email");
            if (email != null && !email.isBlank()) {
                Element contato = createElement(doc, toma, "Contato");
                addText(doc, contato, "Email", email);
            }
        }

        addText(doc, inf, "IncentivoFiscal", "2"); // 2=Não
    }

    public String buildCabecalho() {
        return "<cabecalho xmlns=\"http://www.abrasf.org.br/nfse.xsd\" versao=\"2.02\">" +
               "<versaoDados>2.02</versaoDados></cabecalho>";
    }

    public String toXmlString(Document doc) {
        try {
            var tf = TransformerFactory.newInstance();
            var transformer = tf.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
            var sw = new StringWriter();
            transformer.transform(new DOMSource(doc), new StreamResult(sw));
            return sw.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao serializar XML RPS", e);
        }
    }

    /** "060101" → "06.01" | "06.01" → "06.01" */
    private String normalizeItemListaServico(String codigo) {
        if (codigo == null) return "01.01";
        String digits = codigo.replaceAll("[^0-9]", "");
        if (digits.length() >= 4) {
            return digits.substring(0, 2) + "." + digits.substring(2, 4);
        }
        return codigo;
    }

    private String clean(String s) {
        return s != null ? s.replaceAll("[^0-9]", "") : "";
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
