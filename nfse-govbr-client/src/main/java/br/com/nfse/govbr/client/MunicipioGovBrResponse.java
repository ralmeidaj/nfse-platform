package br.com.nfse.govbr.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MunicipioGovBrResponse(
        @JsonProperty("codigo_ibge") String codigoIbge,
        @JsonProperty("nome") String nome,
        @JsonProperty("uf") String uf,
        @JsonProperty("data_ativacao") String dataAtivacao
) {}
