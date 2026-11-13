package com.horizon.Cosplayforge.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record CriarPedidoRequest(
        @NotNull(message = "Endereço de entrega é obrigatório")
        Long enderecoId,

        // Uma escolha de frete por loja do carrinho
        @NotEmpty(message = "Escolha o frete de cada loja")
        @Valid
        List<FreteEscolhido> fretes
) {
        public record FreteEscolhido(
                @NotNull(message = "Loja é obrigatória")
                Long lojaId,

                @NotNull(message = "Serviço de frete é obrigatório")
                Integer servicoId,

                // O valor que o cliente VIU na tela: se mudou, avisamos em vez de cobrar diferente
                @NotNull(message = "Valor do frete é obrigatório")
                @DecimalMin(value = "0.00", message = "Valor do frete inválido")
                BigDecimal valorEsperado
        ) {}
}