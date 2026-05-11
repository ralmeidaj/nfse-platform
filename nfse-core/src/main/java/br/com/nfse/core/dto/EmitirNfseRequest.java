package br.com.nfse.core.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record EmitirNfseRequest(

        @Size(max = 100)
        String externalRef,

        @NotNull @Valid
        Prestador prestador,

        @NotNull @Valid
        Tomador tomador,

        @NotNull @Valid
        Servico servico

) {
    public record Prestador(
            @NotBlank @Pattern(regexp = "\\d{14}", message = "CNPJ do prestador deve ter 14 dígitos")
            String cnpj,

            @NotBlank @Size(max = 150)
            String razaoSocial,

            @Size(max = 150)
            String nomeFantasia,

            @NotBlank @Size(max = 9)
            String codigoMunicipio
    ) {}

    public record Tomador(
            @Pattern(regexp = "\\d{14}", message = "CNPJ deve ter 14 dígitos")
            String cnpj,

            @Pattern(regexp = "\\d{11}", message = "CPF deve ter 11 dígitos")
            String cpf,

            @NotBlank @Size(max = 150)
            String razaoSocial,

            @NotBlank @Size(max = 150)
            String email,

            @Size(max = 9)
            String cep,

            @Size(max = 125)
            String logradouro,

            @Size(max = 10)
            String numero,

            @Size(max = 60)
            String bairro,

            @Size(max = 9)
            String codigoMunicipio,

            @Size(max = 2)
            String uf
    ) {
        public Tomador {
            if ((cnpj == null || cnpj.isBlank()) && (cpf == null || cpf.isBlank())) {
                throw new IllegalArgumentException("Tomador deve informar CNPJ ou CPF");
            }
        }
    }

    public record Servico(
            @NotBlank @Size(max = 9)
            String codigoServico,

            @NotBlank @Size(max = 2000)
            String discriminacao,

            @NotNull @DecimalMin("0.01")
            BigDecimal valorServicos,

            @NotNull @DecimalMin("0.00") @DecimalMax("100.00")
            BigDecimal aliquota,

            @NotBlank @Size(max = 9)
            String codigoMunicipioIncidencia,

            @Size(max = 10)
            String codigoCnae
    ) {}
}
