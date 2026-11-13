package com.horizon.Cosplayforge.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/** Aceite do orçamento: o cliente escolhe onde receber e qual frete. Mesma ideia do checkout do carrinho. */
public record AceitarOrcamentoRequest(
        @NotNull(message = "Endereço de entrega é obrigatório")
        Long enderecoId,

        @NotNull(message = "Serviço de frete é obrigatório")
        Integer servicoId,

        // O valor que o cliente VIU na tela: se mudou,
        // avisamos em vez de cobrar diferente
        @NotNull(message = "Valor do frete é obrigatório")
        @DecimalMin(value = "0.00", message = "Valor do frete inválido")
        BigDecimal valorEsperado
) {}
