package com.horizon.Cosplayforge.dto;

import com.horizon.Cosplayforge.model.Orcamento;
import com.horizon.Cosplayforge.model.Pedido;
import com.horizon.Cosplayforge.model.SolicitacaoPersonalizacao;
import com.horizon.Cosplayforge.model.StatusPedido;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record PedidoResponse(
        Long id,
        StatusPedido status,
        Long lojaId,
        String lojaNome,
        UUID clienteId,
        String clienteNome,
        List<ItemPedidoResponse> itens,
        BigDecimal valorProdutos,
        BigDecimal valorFrete,
        BigDecimal valorTotal,
        String freteServico,
        Integer fretePrazoDias,
        String codigoRastreio,
        EnderecoResponse enderecoEntrega,
        LocalDateTime dataCriacao,
        Personalizacao personalizacao   // null em pedido comum
) {
    /** Dados do que foi combinado no orçamento (só em pedido que nasceu de uma solicitação). */
    public record Personalizacao(
            Long solicitacaoId,
            Integer quantidade,
            String descricao,
            String tamanho,
            String cor,
            String material,
            String acabamento,
            String observacoes,
            Integer prazoProducaoDias
    ) {
        static Personalizacao de(Orcamento o) {
            SolicitacaoPersonalizacao s = o.getSolicitacao();
            return new Personalizacao(s.getId(), s.getQuantidade(), s.getDescricao(), s.getTamanho(), s.getCor(),
                    s.getMaterial(), s.getAcabamento(), s.getObservacoes(), o.getPrazoDias());
        }
    }

    public static PedidoResponse de(Pedido p) {
        return new PedidoResponse(
                p.getId(), p.getStatus(),
                p.getLoja().getId(), p.getLoja().getNome(),
                p.getCliente().getId(), p.getCliente().getNome(),
                p.getItens().stream().map(ItemPedidoResponse::de).toList(),
                p.getValorProdutos(), p.getValorFrete(), p.getValorTotal(),
                p.getFreteServico(), p.getFretePrazoDias(), p.getCodigoRastreio(),
                EnderecoResponse.de(p.getEnderecoEntrega()), p.getDataCriacao(),
                p.getOrcamento() == null ? null : Personalizacao.de(p.getOrcamento()));
    }
}
