package com.horizon.Cosplayforge.service;

import java.util.List;
import java.util.OptionalDouble;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.horizon.Cosplayforge.dto.AvaliacaoResponse;
import com.horizon.Cosplayforge.dto.AvaliacoesLojaResponse;
import com.horizon.Cosplayforge.dto.AvaliacoesProdutoResponse;
import com.horizon.Cosplayforge.dto.CriarAvaliacaoRequest;
import com.horizon.Cosplayforge.exception.RecursoNaoEncontradoException;
import com.horizon.Cosplayforge.exception.RegraNegocioException;
import com.horizon.Cosplayforge.model.Avaliacao;
import com.horizon.Cosplayforge.model.ItemPedido;
import com.horizon.Cosplayforge.model.Loja;
import com.horizon.Cosplayforge.model.Pedido;
import com.horizon.Cosplayforge.model.Produto;
import com.horizon.Cosplayforge.model.StatusLoja;
import com.horizon.Cosplayforge.model.StatusPedido;
import com.horizon.Cosplayforge.model.StatusProduto;
import com.horizon.Cosplayforge.repository.AvaliacaoRepository;
import com.horizon.Cosplayforge.repository.LojaRepository;
import com.horizon.Cosplayforge.repository.PedidoRepository;
import com.horizon.Cosplayforge.repository.ProdutoRepository;
import com.horizon.Cosplayforge.util.Textos;

@Service
@RequiredArgsConstructor
public class AvaliacaoService {

    private static final int MAXIMO_NA_VITRINE = 50;

    private final AvaliacaoRepository avaliacaoRepository;
    private final PedidoRepository pedidoRepository;
    private final ProdutoRepository produtoRepository;
    private final LojaRepository lojaRepository;

    @Transactional
    public AvaliacaoResponse criar(UUID usuarioId, Long pedidoId, CriarAvaliacaoRequest req) {
        Pedido pedido = obterDoCliente(usuarioId, pedidoId);

        if (pedido.getStatus() != StatusPedido.ENTREGUE) {
            throw new RegraNegocioException("Você só pode avaliar depois que o pedido for entregue.");
        }
        if (req.nota() == null || req.nota() < 1 || req.nota() > 5) {
            throw new RegraNegocioException("A nota deve ser de 1 a 5.");
        }

        Produto produto = null;
        if (req.produtoId() == null) {
            if (avaliacaoRepository.existsByPedidoIdAndProdutoIsNull(pedidoId)) {
                throw new RegraNegocioException("Você já avaliou a loja neste pedido.");
            }
        } else {
            produto = pedido.getItens().stream()
                    .map(ItemPedido::getProduto)
                    .filter(p -> p.getId().equals(req.produtoId()))
                    .findFirst()
                    .orElseThrow(() -> new RegraNegocioException("Este produto não faz parte do pedido."));
            if (avaliacaoRepository.existsByPedidoIdAndProdutoId(pedidoId, produto.getId())) {
                throw new RegraNegocioException("Você já avaliou este produto neste pedido.");
            }
        }

        Avaliacao avaliacao = Avaliacao.builder()
                .cliente(pedido.getCliente())
                .pedido(pedido)
                .produto(produto)
                .nota(req.nota())
                .comentario(Textos.vazioParaNull(req.comentario()))
                .build();
        return AvaliacaoResponse.completa(avaliacaoRepository.save(avaliacao));
    }

    // oq ja foi avaliado

    @Transactional(readOnly = true)
    public List<AvaliacaoResponse> listarDoPedido(UUID usuarioId, Long pedidoId) {
        obterDoCliente(usuarioId, pedidoId);
        return avaliacaoRepository.findByPedidoIdOrderByDataAvaliacaoDesc(pedidoId).stream()
                .map(AvaliacaoResponse::completa).toList();
    }

    // na vitrine com as avaliacoes

    @Transactional(readOnly = true)
    public AvaliacoesProdutoResponse buscarDoProduto(Long produtoId) {
        // Mesma regra do catálogo: produto inativo ou de loja fora do ar não aparece
        Produto produto = produtoRepository.findById(produtoId)
                .filter(p -> p.getStatus() == StatusProduto.ATIVO && p.getLoja().getStatus() == StatusLoja.ATIVA)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto não encontrado"));

        Long lojaId = produto.getLoja().getId();
        List<AvaliacaoResponse> avaliacoes = avaliacaoRepository.findByProdutoIdOrderByDataAvaliacaoDesc(produtoId)
                .stream().limit(MAXIMO_NA_VITRINE).map(AvaliacaoResponse::publica).toList();

        return new AvaliacoesProdutoResponse(
                arredondar(avaliacaoRepository.mediaNotaDoProduto(produtoId)),
                avaliacaoRepository.countByProdutoId(produtoId),
                arredondar(avaliacaoRepository.mediaNotaDaLoja(lojaId)),
                avaliacaoRepository.totalAvaliacoesDaLoja(lojaId),
                avaliacoes);
    }

    // ---------- Vendedor ----------

    @Transactional(readOnly = true)
    public AvaliacoesLojaResponse listarDaLoja(UUID usuarioId) {
        Loja loja = lojaRepository.findByProprietarioId(usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Você ainda não possui uma loja."));

        List<Avaliacao> todas = avaliacaoRepository.findTodasDaLoja(loja.getId());
        List<Avaliacao> daLoja = todas.stream().filter(a -> a.getProduto() == null).toList();
        List<Avaliacao> dosProdutos = todas.stream().filter(a -> a.getProduto() != null).toList();

        return new AvaliacoesLojaResponse(
                media(daLoja), daLoja.size(),
                media(dosProdutos), dosProdutos.size(),
                todas.stream().map(AvaliacaoResponse::completa).toList());
    }

    // metodos

    private Pedido obterDoCliente(UUID usuarioId, Long pedidoId) {
        return pedidoRepository.findByIdAndClienteId(pedidoId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
    }

    private static Double media(List<Avaliacao> avaliacoes) {
        OptionalDouble m = avaliacoes.stream().mapToInt(Avaliacao::getNota).average();
        return m.isPresent() ? arredondar(m.getAsDouble()) : null;
    }

    // Uma casa decimal; null continua null (ainda não há avaliações)
    private static Double arredondar(Double valor) {
        return valor == null ? null : Math.round(valor * 10.0) / 10.0;
    }
}
