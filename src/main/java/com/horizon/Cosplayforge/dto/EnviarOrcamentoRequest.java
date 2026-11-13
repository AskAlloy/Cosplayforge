package com.horizon.Cosplayforge.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Orçamento do vendedor. O valor é o TOTAL do pedido personalizado (todas as unidades), sem o frete. */
public record EnviarOrcamentoRequest(
        @NotNull(message = "Informe o valor do orçamento")
        @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
        @Digits(integer = 8, fraction = 2, message = "Valor inválido")
        BigDecimal valor,

        @NotNull(message = "Informe o prazo de produção")
        @Min(value = 1, message = "O prazo deve ser de 1 dia ou mais")
        @Max(value = 365, message = "O prazo máximo é de 365 dias")
        Integer prazoDias,

        @Size(max = 255, message = "A mensagem pode ter até 255 caracteres")
        String descricao
) {}
