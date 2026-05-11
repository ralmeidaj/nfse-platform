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

            Element serv = createElement(doc, inf, "Servico");

            // Bethav2 schema: IssRetido is sibling of Valores (not inside it)
            Element valores = createElement(doc, serv, "Valores");
            addText(doc, valores, "ValorServicos", vServ.toPlainString());

            // E221: ValorIss and Aliquota must only be sent when:
            //   (a) ISS is due to another municipality (codMun != prestador's municipality), OR
            //   (b) prestador is Simples Nacional (opSimpNac=1) AND IssRetido=1
            // For standard case (IssRetido=2, same municipality, non-Simples), omit them.
            String opSimpNac = prestador != null ? prestador.getOrDefault("opSimpNac", "2").toString() : "2";
            String prestMun = prestador != null ? (String) prestador.get("codigoMunicipio") : "";
            boolean servicoOutroMunicipio = !codMun.equals(prestMun);
            boolean simplesNacionalComRetencao = "1".equals(opSimpNac);
            if (servicoOutroMunicipio || simplesNacionalComRetencao) {
                BigDecimal aliq = new BigDecimal(servico.get("aliquota").toString()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal valorIss = vServ.multiply(aliq).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                addText(doc, valores, "ValorIss", valorIss.toPlainString());
                addText(doc, valores, "Aliquota", aliq.toPlainString());
            }

            addText(doc, serv, "IssRetido", "2"); // Bethav2: IssRetido at Servico level
            addText(doc, serv, "ItemListaServico", codigoServico);
            String codigoCnae = servico.get("codigoCnae") != null ? servico.get("codigoCnae").toString() : null;
            if (codigoCnae != null && !codigoCnae.isBlank()) {
                addText(doc, serv, "CodigoCnae", codigoCnae.replaceAll("[^0-9]", ""));
            }
            addText(doc, serv, "CodigoTributacaoMunicipio", codigoServico.replace(".", ""));
            addText(doc, serv, "Discriminacao", discriminacao);
            addText(doc, serv, "CodigoMunicipio", codMun);
            addText(doc, serv, "ExigibilidadeISS", "1"); // 1=Exigível (required in Bethav2)
            addText(doc, serv, "MunicipioIncidencia", codMun);
        }

        // <Prestador> — Bethav2 sequence: Servico → Prestador → Tomador → OptanteSimplesNacional → IncentivoFiscal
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

            // WebISS TcEndereco sequence: Endereco(logradouro), Numero, Complemento, Bairro,
            // CodigoMunicipio, Uf, Cep — CodigoPais is NOT in the WebISS schema (causes E160)
            String logradouro = (String) tomador.get("logradouro");
            String numero = (String) tomador.get("numero");
            String bairro = (String) tomador.get("bairro");
            String codigoMunicipioTom = (String) tomador.get("codigoMunicipio");
            String ufTom = (String) tomador.get("uf");
            String cepTom = clean((String) tomador.get("cep"));
            if (logradouro != null || numero != null || bairro != null
                    || codigoMunicipioTom != null || ufTom != null || !cepTom.isEmpty()) {
                Element end = createElement(doc, toma, "Endereco");
                if (logradouro != null && !logradouro.isBlank()) addText(doc, end, "Endereco", logradouro);
                if (numero != null && !numero.isBlank()) addText(doc, end, "Numero", numero);
                if (bairro != null && !bairro.isBlank()) addText(doc, end, "Bairro", bairro);
                if (codigoMunicipioTom != null && !codigoMunicipioTom.isBlank()) addText(doc, end, "CodigoMunicipio", codigoMunicipioTom);
                if (ufTom != null && !ufTom.isBlank()) addText(doc, end, "Uf", ufTom);
                if (!cepTom.isEmpty()) addText(doc, end, "Cep", cepTom);
            }

            String email = (String) tomador.get("email");
            if (email != null && !email.isBlank()) {
                Element contato = createElement(doc, toma, "Contato");
                addText(doc, contato, "Email", email);
            }
        }

        // RegimeEspecialTributacao: only send when valid (1-6), field is optional in schema
        String regEspTribFinal = prestador != null ? prestador.getOrDefault("regEspTrib", "0").toString() : "0";
        int regEspInt = Integer.parseInt(regEspTribFinal);
        if (regEspInt >= 1 && regEspInt <= 6) {
            addText(doc, inf, "RegimeEspecialTributacao", String.valueOf(regEspInt));
        }

        // OptanteSimplesNacional after Tomador (Bethav2 sequence position 9)
        String opSimpNac = prestador != null ? prestador.getOrDefault("opSimpNac", "2").toString() : "2";
        String optante = "1".equals(opSimpNac) ? "1" : "2";
        addText(doc, inf, "OptanteSimplesNacional", optante);

        addText(doc, inf, "IncentivoFiscal", "2"); // 2=Não
    }

    public Document buildCancelarNfseEnvio(String nfseNumber, String cnpj,
                                           String inscricaoMunicipal, String codigoMunicipio) {
        try {
            var dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            var doc = dbf.newDocumentBuilder().newDocument();

            // Bethav2 (WebISS): CancelarNfseEnvio → Pedido → InfPedidoCancelamento
            Element root = doc.createElementNS(NS, "CancelarNfseEnvio");
            doc.appendChild(root);

            Element pedido = doc.createElementNS(NS, "Pedido");
            root.appendChild(pedido);

            Element inf = doc.createElementNS(NS, "InfPedidoCancelamento");
            inf.setAttribute("Id", "CANCEL" + nfseNumber);
            pedido.appendChild(inf);

            Element ident = createElement(doc, inf, "IdentificacaoNfse");
            addText(doc, ident, "Numero", nfseNumber);
            Element cpfCnpj = createElement(doc, ident, "CpfCnpj");
            addText(doc, cpfCnpj, "Cnpj", cnpj != null ? cnpj.replaceAll("[^0-9]", "") : "");
            if (inscricaoMunicipal != null && !inscricaoMunicipal.isBlank()) {
                addText(doc, ident, "InscricaoMunicipal", inscricaoMunicipal);
            }
            addText(doc, ident, "CodigoMunicipio", codigoMunicipio);
            addText(doc, inf, "CodigoCancelamento", "2");

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao construir XML cancelamento WebISS", e);
        }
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
