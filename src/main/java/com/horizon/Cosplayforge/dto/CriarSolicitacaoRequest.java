package com.horizon.Cosplayforge.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** O que o cliente envia ao vendedor:
 * "quero o item assim, com isto escrito...".
 * */
public record CriarSolicitacaoRequest(
        @NotNull(message = "Produto é obrigatório")
        Long produtoId,

        @NotNull(message = "Informe a quantidade")
        @Min(value = 1, message = "A quantidade deve ser de 1 ou mais")
        @Max(value = 100, message = "A quantidade máxima por solicitação é 100")
        Integer quantidade,

        @NotBlank(message = "Descreva como você quer o item")
        @Size(max = 2000, message = "A descrição pode ter até 2000 caracteres")
        String descricao,

        @Size(max = 50, message = "Tamanho: até 50 caracteres")
        String tamanho,

        @Size(max = 50, message = "Cor: até 50 caracteres")
        String cor,

        @Size(max = 100, message = "Material: até 100 caracteres")
        String material,

        @Size(max = 100, message = "Acabamento: até 100 caracteres")
        String acabamento,

        @Size(max = 1000, message = "As observações podem ter até 1000 caracteres")
        String observacoes
) {}
