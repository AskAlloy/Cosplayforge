package com.horizon.Cosplayforge.dto;

import java.util.List;

public record AvaliacoesLojaResponse(

        Double mediaLoja,        // avaliações da loja em si
        long totalLoja,
        Double mediaProdutos,    // avaliações dos produtos da loja
        long totalProdutos,
        List<AvaliacaoResponse> avaliacoes
) {
}
