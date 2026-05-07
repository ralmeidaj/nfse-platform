package br.com.nfse.salvador.xml;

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
public class SalvadorRpsXmlBuilder {

    private static final String NS = "http://www.abrasf.org.br/ABRASF/arquivos/nfse.xsd";

    @SuppressWarnings("unchecked")
    public Document buildEnviarLoteRps(Map<String, Object> payload, long rpsNumero) {
        try {
            Map<String, Object> prestador = (Map<String, Object>) payload.get("prestador");
            Map<String, Object> tomador   = (Map<String, Object>) payload.get("tomador");
            Map<String, Object> servico   = (Map<String, Object>) payload.get("servico");

            String cnpjPrest     = clean((String) prestador.get("cnpj"));
            String inscMun       = (String) prestador.getOrDefault("inscricaoMunicipal", "");
            String opSimpNac     = prestador.getOrDefault("opSimpNac", "1").toString();
            String optante       = "2".equals(opSimpNac) ? "2" : "1";
            String regEspTrib    = prestador.getOrDefault("regEspTrib", "0").toString();
            String today         = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
            String rpsId         = "RPS" + rpsNumero;

            BigDecimal vServ = new BigDecimal(servico.get("valorServicos").toString()).setScale(2, RoundingMode.HALF_UP);
            String codigoServico = normalizeItemListaServico((String) servico.get("codigoServico"));
            String discriminacao = (String) servico.get("discriminacao");
            String codMun        = (String) servico.getOrDefault("codigoMunicipioIncidencia",
                    prestador.getOrDefault("codigoMunicipio", "2927408"));

            var dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            var doc = dbf.newDocumentBuilder().newDocument();

            Element root = doc.createElementNS(NS, "EnviarLoteRpsEnvio");
            doc.appendChild(root);

            Element lote = createElement(doc, root, "LoteRps");
            lote.setAttribute("versao", "1.00");

            addText(doc, lote, "NumeroLote", String.valueOf(rpsNumero));
            addText(doc, lote, "Cnpj", cnpjPrest);
            if (!inscMun.isBlank()) {
                addText(doc, lote, "InscricaoMunicipal", inscMun);
            }
            addText(doc, lote, "QuantidadeRps", "1");

            Element listaRps = createElement(doc, lote, "ListaRps");
            Element rps      = createElement(doc, listaRps, "Rps");
            Element infRps   = createElement(doc, rps, "InfRps");
            infRps.setAttribute("Id", rpsId);

            Element idRps = createElement(doc, infRps, "IdentificacaoRps");
            addText(doc, idRps, "Numero",  String.valueOf(rpsNumero));
            addText(doc, idRps, "Serie",   "RPS");
            addText(doc, idRps, "Tipo",    "1");

            addText(doc, infRps, "DataEmissao",           today);
            addText(doc, infRps, "NaturezaOperacao",      "1");
            addText(doc, infRps, "OptanteSimplesNacional", optante);
            addText(doc, infRps, "IncentivadorCultural",  "2");
            addText(doc, infRps, "Status",                "1");

            Element serv   = createElement(doc, infRps, "Servico");
            Element valores = createElement(doc, serv, "Valores");
            addText(doc, valores, "ValorServicos", vServ.toPlainString());
            addText(doc, valores, "IssRetido", "2");
            if ("0".equals(regEspTrib)) {
                BigDecimal aliq = new BigDecimal(servico.get("aliquota").toString()).setScale(2, RoundingMode.HALF_UP);
                addText(doc, valores, "Aliquota", aliq.toPlainString());
            }

            addText(doc, serv, "ItemListaServico",          codigoServico);
            addText(doc, serv, "CodigoTributacaoMunicipio", codigoServico.replace(".", ""));
            addText(doc, serv, "Discriminacao",             discriminacao);
            addText(doc, serv, "CodigoMunicipio",           codMun);

            Element prest   = createElement(doc, infRps, "Prestador");
            addText(doc, prest, "Cnpj", cnpjPrest);
            if (!inscMun.isBlank()) {
                addText(doc, prest, "InscricaoMunicipal", inscMun);
            }

            if (tomador != null) {
                Element toma       = createElement(doc, infRps, "Tomador");
                String cnpjTom     = clean((String) tomador.get("cnpj"));
                String cpfTom      = clean((String) tomador.get("cpf"));
                if (!cnpjTom.isEmpty() || !cpfTom.isEmpty()) {
                    Element idTom      = createElement(doc, toma, "IdentificacaoTomador");
                    Element cpfCnpjTom = createElement(doc, idTom, "CpfCnpj");
                    if (!cnpjTom.isEmpty()) addText(doc, cpfCnpjTom, "Cnpj", cnpjTom);
                    else                    addText(doc, cpfCnpjTom, "Cpf",  cpfTom);
                }
                addText(doc, toma, "RazaoSocial", (String) tomador.getOrDefault("razaoSocial", ""));

                String cep = (String) tomador.get("cep");
                if (cep != null && !cep.isBlank()) {
                    Element end = createElement(doc, toma, "Endereco");
                    addText(doc, end, "Logradouro",      (String) tomador.getOrDefault("logradouro", ""));
                    addText(doc, end, "Numero",          (String) tomador.getOrDefault("numero", "S/N"));
                    addText(doc, end, "Bairro",          (String) tomador.getOrDefault("bairro", ""));
                    addText(doc, end, "CodigoMunicipio", (String) tomador.getOrDefault("codigoMunicipio", ""));
                    addText(doc, end, "Uf",              (String) tomador.getOrDefault("uf", ""));
                    addText(doc, end, "Cep",             clean(cep));
                }

                String email = (String) tomador.get("email");
                if (email != null && !email.isBlank()) {
                    Element contato = createElement(doc, toma, "Contato");
                    addText(doc, contato, "Email", email);
                }
            }

            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao construir XML RPS Salvador", e);
        }
    }

    public String buildConsultarSituacaoLoteRps(String protocolo, String cnpjPrestador, String inscricaoMunicipal) {
        return "<ConsultarSituacaoLoteRpsEnvio xmlns=\"" + NS + "\">" +
               "<Prestador>" +
               "<Cnpj>" + cnpjPrestador + "</Cnpj>" +
               (inscricaoMunicipal != null && !inscricaoMunicipal.isBlank()
                   ? "<InscricaoMunicipal>" + inscricaoMunicipal + "</InscricaoMunicipal>" : "") +
               "</Prestador>" +
               "<Protocolo>" + protocolo + "</Protocolo>" +
               "</ConsultarSituacaoLoteRpsEnvio>";
    }

    public String buildConsultarNfseRps(long rpsNumero, String cnpjPrestador, String inscricaoMunicipal) {
        return "<ConsultarNfseRpsEnvio xmlns=\"" + NS + "\">" +
               "<IdentificacaoRps>" +
               "<Numero>" + rpsNumero + "</Numero>" +
               "<Serie>RPS</Serie>" +
               "<Tipo>1</Tipo>" +
               "</IdentificacaoRps>" +
               "<Prestador>" +
               "<Cnpj>" + cnpjPrestador + "</Cnpj>" +
               (inscricaoMunicipal != null && !inscricaoMunicipal.isBlank()
                   ? "<InscricaoMunicipal>" + inscricaoMunicipal + "</InscricaoMunicipal>" : "") +
               "</Prestador>" +
               "</ConsultarNfseRpsEnvio>";
    }

    public String buildCabecalho() {
        return "<cabecalho xmlns=\"" + NS + "\" versao=\"1.00\"><versaoDados>1.00</versaoDados></cabecalho>";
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
            throw new IllegalStateException("Erro ao serializar XML Salvador", e);
        }
    }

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
