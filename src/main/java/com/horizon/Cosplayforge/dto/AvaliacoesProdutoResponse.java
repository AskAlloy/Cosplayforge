package com.horizon.Cosplayforge.dto;

import java.util.List;

public record AvaliacoesProdutoResponse(
        Double mediaProduto,     // null enquanto não há avaliações
        long totalProduto,
        Double mediaLoja,        // null enquanto não há avaliações
        long totalLoja,
        List<AvaliacaoResponse> avaliacoes
) {
}
