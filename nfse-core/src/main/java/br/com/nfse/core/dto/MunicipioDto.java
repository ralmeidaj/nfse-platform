package br.com.nfse.core.dto;

public record MunicipioDto(
        String codigoIbge,
        String nome,
        String uf,
        String dataAtivacao
) {}
