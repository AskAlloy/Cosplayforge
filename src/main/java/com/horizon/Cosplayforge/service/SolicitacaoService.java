package com.horizon.Cosplayforge.service;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.horizon.Cosplayforge.model.StatusLoja;
import com.horizon.Cosplayforge.model.StatusOrcamento;
import com.horizon.Cosplayforge.model.StatusProduto;
import com.horizon.Cosplayforge.model.StatusSolicitacao;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.horizon.Cosplayforge.dto.AceitarOrcamentoRequest;
import com.horizon.Cosplayforge.dto.CriarSolicitacaoRequest;
import com.horizon.Cosplayforge.dto.EnviarOrcamentoRequest;
import com.horizon.Cosplayforge.dto.FreteResponse;
import com.horizon.Cosplayforge.dto.OrcamentoResponse;
import com.horizon.Cosplayforge.dto.PedidoResponse;
import com.horizon.Cosplayforge.dto.SolicitacaoResponse;
import com.horizon.Cosplayforge.exception.RecursoNaoEncontradoException;
import com.horizon.Cosplayforge.exception.RegraNegocioException;
import com.horizon.Cosplayforge.model.*;
import com.horizon.Cosplayforge.repository.*;
import com.horizon.Cosplayforge.util.Textos;

import lombok.RequiredArgsConstructor;

/**
 * Fluxo de personalização:
 * cliente solicita -> vendedor envia orçamento -> cliente aceita (vira PEDIDO pendente, que segue para o pagamento)
 * ou recusa. Se o cliente recusar, o vendedor pode revisar e reenviar o orçamento.
 */
@Service
@RequiredArgsConstructor
public class SolicitacaoService {

    // Enquanto estiver num destes status o vendedor pode enviar/revisar o orçamento ou recusar a solicitação
    private static final Set<StatusSolicitacao> EM_NEGOCIACAO = EnumSet.of(
            StatusSolicitacao.ENVIADA, StatusSolicitacao.AGUARDANDO_ORCAMENTO,
            StatusSolicitacao.ORCAMENTO_ENVIADO, StatusSolicitacao.ORCAMENTO_RECUSADO);

    private final SolicitacaoPersonalizacaoRepository solicitacaoRepository;
    private final OrcamentoRepository orcamentoRepository;
    private final PedidoRepository pedidoRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EnderecoRepository enderecoRepository;
    private final LojaRepository lojaRepository;
    private final FreteService freteService;
    private final PedidoService pedidoService;

    // ---------------- CLIENTE ----------------

    @Transactional
    public SolicitacaoResponse criar(UUID usuarioId, CriarSolicitacaoRequest req) {
        Produto produto = produtoRepository.findById(req.produtoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto não encontrado."));

        if (!Boolean.TRUE.equals(produto.getPersonalizavel())) {
            throw new RegraNegocioException("Este produto não aceita personalização.");
        }
        if (produto.getStatus() != StatusProduto.ATIVO || produto.getLoja().getStatus() != StatusLoja.ATIVA) {
            throw new RegraNegocioException("O produto \"" + produto.getNome() + "\" não está disponível no momento.");
        }
        if (produto.getLoja().getProprietario().getId().equals(usuarioId)) {
            throw new RegraNegocioException("Você não pode solicitar personalização de um produto da sua própria loja.");
        }

        Usuario cliente = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        SolicitacaoPersonalizacao solicitacao = solicitacaoRepository.save(SolicitacaoPersonalizacao.builder()
                .cliente(cliente)
                .produto(produto)
                .quantidade(req.quantidade())
                .descricao(req.descricao().trim())
                .tamanho(Textos.vazioParaNull(req.tamanho()))
                .cor(Textos.vazioParaNull(req.cor()))
                .material(Textos.vazioParaNull(req.material()))
                .acabamento(Textos.vazioParaNull(req.acabamento()))
                .observacoes(Textos.vazioParaNull(req.observacoes()))
                .build());
        return montar(solicitacao);
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoResponse> listarDoCliente(UUID usuarioId) {
        return solicitacaoRepository.findByClienteIdOrderByDataCriacaoDesc(usuarioId).stream()
                .map(this::montar).toList();
    }

    @Transactional(readOnly = true)
    public SolicitacaoResponse buscarDoCliente(UUID usuarioId, Long id) {
        return montar(obterDoCliente(usuarioId, id));
    }

    /** Opções de frete para o endereço escolhido, antes de o cliente aceitar o orçamento. */
    @Transactional(readOnly = true)
    public FreteResponse cotarFrete(UUID usuarioId, Long id, Long enderecoId) {
        SolicitacaoPersonalizacao solicitacao = obterDoCliente(usuarioId, id);
        exigirOrcamentoPendente(solicitacao);

        Endereco destino = enderecoRepository.findByIdAndUsuarioId(enderecoId, usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Endereço de entrega não encontrado."));

        Produto produto = solicitacao.getProduto();
        List<FreteResponse.Opcao> opcoes = freteService
                .cotarProduto(destino, produto, solicitacao.getQuantidade()).stream()
                .map(o -> new FreteResponse.Opcao(o.id(), o.name(), o.price(), o.deliveryTime()))
                .toList();

        Loja loja = produto.getLoja();
        return new FreteResponse(List.of(new FreteResponse.LojaFrete(loja.getId(), loja.getNome(), opcoes)));
    }

    /** Aceitar o orçamento cria o pedido (PENDENTE), que segue para o pagamento. */
    @Transactional
    public PedidoResponse aceitar(UUID usuarioId, Long id, AceitarOrcamentoRequest req) {
        SolicitacaoPersonalizacao solicitacao = obterDoCliente(usuarioId, id);
        Orcamento orcamento = exigirOrcamentoPendente(solicitacao);

        if (solicitacao.getProduto().getLoja().getStatus() != StatusLoja.ATIVA) {
            throw new RegraNegocioException("A loja não está disponível no momento.");
        }

        // Se algo falhar aqui dentro (frete, endereço...), nada é gravado: o orçamento continua aberto
        Pedido pedido = pedidoService.criarDeOrcamento(usuarioId, orcamento, req);

        orcamento.setStatus(StatusOrcamento.ACEITO);
        solicitacao.setStatus(StatusSolicitacao.ORCAMENTO_ACEITO);
        return PedidoResponse.de(pedido);
    }

    @Transactional
    public SolicitacaoResponse recusarOrcamento(UUID usuarioId, Long id) {
        SolicitacaoPersonalizacao solicitacao = obterDoCliente(usuarioId, id);
        Orcamento orcamento = exigirOrcamentoPendente(solicitacao);

        orcamento.setStatus(StatusOrcamento.RECUSADO);
        solicitacao.setStatus(StatusSolicitacao.ORCAMENTO_RECUSADO);
        return montar(solicitacao);
    }

    // ---------------- VENDEDOR ----------------

    @Transactional(readOnly = true)
    public List<SolicitacaoResponse> listarDaLoja(UUID usuarioId, StatusSolicitacao status) {
        Long lojaId = lojaDoVendedor(usuarioId).getId();
        return solicitacaoRepository.findDaLoja(lojaId).stream()
                .filter(s -> status == null || s.getStatus() == status)
                .map(this::montar).toList();
    }

    @Transactional(readOnly = true)
    public SolicitacaoResponse buscarDaLoja(UUID usuarioId, Long id) {
        return montar(obterDaLoja(usuarioId, id));
    }

    /** Cria o orçamento, ou revisa o que já existe, e já envia ao cliente. */
    @Transactional
    public SolicitacaoResponse enviarOrcamento(UUID usuarioId, Long id, EnviarOrcamentoRequest req) {
        SolicitacaoPersonalizacao solicitacao = obterDaLoja(usuarioId, id);
        exigirEmNegociacao(solicitacao, "receber orçamento");

        Orcamento orcamento = orcamentoRepository.findBySolicitacaoId(id)
                .orElseGet(() -> Orcamento.builder().solicitacao(solicitacao).build());
        orcamento.setValor(req.valor());
        orcamento.setPrazoDias(req.prazoDias());
        orcamento.setDescricao(Textos.vazioParaNull(req.descricao()));
        orcamento.setStatus(StatusOrcamento.ENVIADO);
        orcamentoRepository.save(orcamento);

        solicitacao.setStatus(StatusSolicitacao.ORCAMENTO_ENVIADO);
        solicitacao.setMotivoRecusa(null);
        return montar(solicitacao);
    }

    @Transactional
    public SolicitacaoResponse recusar(UUID usuarioId, Long id, String motivo) {
        SolicitacaoPersonalizacao solicitacao = obterDaLoja(usuarioId, id);
        exigirEmNegociacao(solicitacao, "ser recusada");

        // Se já havia um orçamento na mesa, ele deixa de valer
        orcamentoRepository.findBySolicitacaoId(id).ifPresent(o -> o.setStatus(StatusOrcamento.RECUSADO));

        solicitacao.setStatus(StatusSolicitacao.RECUSADA);
        solicitacao.setMotivoRecusa(Textos.vazioParaNull(motivo));
        return montar(solicitacao);
    }

    // ---------------- Métodos internos ----------------

    private SolicitacaoResponse montar(SolicitacaoPersonalizacao s) {
        Orcamento orcamento = orcamentoRepository.findBySolicitacaoId(s.getId()).orElse(null);
        Long pedidoId = null;
        if (orcamento != null && orcamento.getStatus() == StatusOrcamento.ACEITO) {
            pedidoId = pedidoRepository.findByOrcamentoId(orcamento.getId()).map(Pedido::getId).orElse(null);
        }
        return SolicitacaoResponse.de(s, orcamento == null ? null : OrcamentoResponse.de(orcamento), pedidoId);
    }

    /** Só dá para responder (aceitar/recusar/cotar) um orçamento que foi enviado e ainda está em aberto. */
    private Orcamento exigirOrcamentoPendente(SolicitacaoPersonalizacao solicitacao) {
        if (solicitacao.getStatus() != StatusSolicitacao.ORCAMENTO_ENVIADO) {
            throw new RegraNegocioException("Esta solicitação não tem um orçamento aguardando a sua resposta.");
        }
        Orcamento orcamento = orcamentoRepository.findBySolicitacaoId(solicitacao.getId())
                .orElseThrow(() -> new RegraNegocioException("Orçamento não encontrado."));
        if (orcamento.getStatus() != StatusOrcamento.ENVIADO) {
            throw new RegraNegocioException("Este orçamento não está mais disponível.");
        }
        return orcamento;
    }

    private void exigirEmNegociacao(SolicitacaoPersonalizacao solicitacao, String acao) {
        if (!EM_NEGOCIACAO.contains(solicitacao.getStatus())) {
            throw new RegraNegocioException("Esta solicitação não pode mais " + acao + " (situação atual: "
                    + solicitacao.getStatus() + ").");
        }
    }

    private SolicitacaoPersonalizacao obterDoCliente(UUID usuarioId, Long id) {
        return solicitacaoRepository.findByIdAndClienteId(id, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Solicitação não encontrada."));
    }

    private SolicitacaoPersonalizacao obterDaLoja(UUID usuarioId, Long id) {
        return solicitacaoRepository.findByIdAndLojaId(id, lojaDoVendedor(usuarioId).getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Solicitação não encontrada."));
    }

    private Loja lojaDoVendedor(UUID usuarioId) {
        return lojaRepository.findByProprietarioId(usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Você ainda não possui uma loja."));
    }
}
