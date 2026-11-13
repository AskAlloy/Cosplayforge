package com.horizon.Cosplayforge.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.horizon.Cosplayforge.model.SolicitacaoPersonalizacao;
import com.horizon.Cosplayforge.model.StatusSolicitacao;

public record SolicitacaoResponse(
        Long id,
        StatusSolicitacao status,
        Long produtoId,
        String produtoNome,
        String produtoImagem,
        Long lojaId,
        String lojaNome,
        UUID clienteId,
        String clienteNome,
        Integer quantidade,
        String descricao,
        String tamanho,
        String cor,
        String material,
        String acabamento,
        String observacoes,
        String motivoRecusa,
        OrcamentoResponse orcamento,   // null enquanto o vendedor não respondeu
        Long pedidoId,                 // preenchido quando o orçamento foi aceito
        LocalDateTime dataCriacao,
        LocalDateTime dataAtualizacao
) {
    public static SolicitacaoResponse de(SolicitacaoPersonalizacao s, OrcamentoResponse orcamento, Long pedidoId) {
        return new SolicitacaoResponse(
                s.getId(), s.getStatus(),
                s.getProduto().getId(), s.getProduto().getNome(), s.getProduto().getImagem(),
                s.getProduto().getLoja().getId(), s.getProduto().getLoja().getNome(),
                s.getCliente().getId(), s.getCliente().getNome(),
                s.getQuantidade(), s.getDescricao(), s.getTamanho(), s.getCor(), s.getMaterial(),
                s.getAcabamento(), s.getObservacoes(), s.getMotivoRecusa(),
                orcamento, pedidoId, s.getDataCriacao(), s.getDataAtualizacao());
    }
}
