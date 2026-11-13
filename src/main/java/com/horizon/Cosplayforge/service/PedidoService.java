package com.horizon.Cosplayforge.service;

import com.horizon.Cosplayforge.dto.AceitarOrcamentoRequest;
import com.horizon.Cosplayforge.dto.AtualizarStatusPedidoRequest;
import com.horizon.Cosplayforge.dto.CriarPedidoRequest;
import com.horizon.Cosplayforge.dto.PedidoResponse;
import com.horizon.Cosplayforge.model.StatusPedido;
import com.horizon.Cosplayforge.exception.RecursoNaoEncontradoException;
import com.horizon.Cosplayforge.exception.RegraNegocioException;
import com.horizon.Cosplayforge.model.*;
import com.horizon.Cosplayforge.repository.*;
import com.horizon.Cosplayforge.util.Textos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.horizon.Cosplayforge.client.SuperFreteOpcao;
import java.math.RoundingMode;

import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PedidoService {
    private final FreteService freteService;

    private static final Set<StatusPedido> STATUS_DO_VENDEDOR = EnumSet.of(
            StatusPedido.EM_PRODUCAO, StatusPedido.PRONTO, StatusPedido.ENVIADO, StatusPedido.ENTREGUE);

    private final PedidoRepository pedidoRepository;
    private final CarrinhoRepository carrinhoRepository;
    private final ItemCarrinhoRepository itemCarrinhoRepository;
    private final ProdutoRepository produtoRepository;
    private final EnderecoRepository enderecoRepository;
    private final UsuarioRepository usuarioRepository;
    private final LojaRepository lojaRepository;
    private final CarrinhoService carrinhoService;

    // Aba para os clientes

    @Transactional
    public List<PedidoResponse> criar(UUID usuarioId, CriarPedidoRequest req) {
        Endereco enderecoCliente = enderecoRepository.findByIdAndUsuarioId(req.enderecoId(), usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Endereço de entrega não encontrado."));

        Carrinho carrinho = carrinhoRepository.findByUsuarioId(usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Seu carrinho está vazio."));
        List<ItemCarrinho> itens = itemCarrinhoRepository.findByCarrinhoId(carrinho.getId());
        if (itens.isEmpty()) {
            throw new RegraNegocioException("Seu carrinho está vazio.");
        }

        // caso o carrinho seja velho isso valida se o produto ainda esta ativo
        itens.forEach(i -> carrinhoService.validarItem(i.getProduto(), usuarioId, i.getQuantidade()));

        Usuario cliente = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
        // Uma escolha de frete por loja do carrinho: nem faltando, nem sobrando
        Map<Long, CriarPedidoRequest.FreteEscolhido> escolhas = new HashMap<>();
        for (CriarPedidoRequest.FreteEscolhido f : req.fretes()) {
            if (escolhas.put(f.lojaId(), f) != null) {
                throw new RegraNegocioException("O frete da mesma loja foi informado mais de uma vez.");
            }
        }

        List<Pedido> pedidos = new ArrayList<>();
        for (List<ItemCarrinho> daLoja : CarrinhoService.agruparPorLoja(itens).values()) {
            Loja loja = daLoja.get(0).getProduto().getLoja();
            CriarPedidoRequest.FreteEscolhido escolha = escolhas.remove(loja.getId());
            if (escolha == null) {
                throw new RegraNegocioException("Escolha o frete da loja \"" + loja.getNome() + "\".");
            }
            pedidos.add(montarPedido(cliente, daLoja, enderecoCliente, escolha));
        }
        if (!escolhas.isEmpty()) {
            throw new RegraNegocioException("Há frete escolhido para uma loja que não está no seu carrinho.");
        }

        // para clientes disputando o ultimo pacote

        itens.stream().sorted(Comparator.comparing(i -> i.getProduto().getId())).forEach(i -> {
            if (produtoRepository.baixarEstoque(i.getProduto().getId(), i.getQuantidade()) == 0) {
                throw new RegraNegocioException("Estoque insuficiente para \"" + i.getProduto().getNome()
                        + "\". Atualize seu carrinho.");
            }
        });

        // salvar o historico do endereco, se o cliente editar ou apagar o endereço dele depois.

        Endereco entrega = enderecoRepository.save(copiar(enderecoCliente));
        pedidos.forEach(p -> {
            p.setEnderecoEntrega(entrega);
            pedidoRepository.save(p);
        });

        //compra feita, esvazie o carrinho

        itemCarrinhoRepository.deleteByCarrinhoId(carrinho.getId());

        return pedidos.stream().map(PedidoResponse::de).toList();
    }

    /**
     * Pedido que nasce de um orçamento aceito (item personalizado). Chamado pelo SolicitacaoService,
     * que já validou o dono e o status da solicitação.
     * - valorProdutos é o valor do orçamento (RN008 continua valendo: total = produtos + frete);
     * - não mexe em estoque: o item é feito sob encomenda;
     * - o frete vem SEMPRE de uma cotação feita agora, como no checkout do carrinho.
     */
    @Transactional
    public Pedido criarDeOrcamento(UUID usuarioId, Orcamento orcamento, AceitarOrcamentoRequest req) {
        SolicitacaoPersonalizacao solicitacao = orcamento.getSolicitacao();
        Produto produto = solicitacao.getProduto();
        Loja loja = produto.getLoja();

        Endereco enderecoCliente = enderecoRepository.findByIdAndUsuarioId(req.enderecoId(), usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Endereço de entrega não encontrado."));

        SuperFreteOpcao frete = freteService.cotarProduto(enderecoCliente, produto, solicitacao.getQuantidade()).stream()
                .filter(o -> Objects.equals(o.id(), req.servicoId()))
                .findFirst()
                .orElseThrow(() -> new RegraNegocioException(
                        "O frete escolhido não está disponível. Atualize as opções de frete."));

        BigDecimal valorFrete = frete.price().setScale(2, RoundingMode.HALF_UP);
        if (valorFrete.compareTo(req.valorEsperado()) != 0) {
            throw new RegraNegocioException("O frete mudou para R$ "
                    + valorFrete.toPlainString().replace('.', ',') + ". Confira e aceite novamente.");
        }

        BigDecimal valorProdutos = orcamento.getValor();
        Pedido pedido = Pedido.builder()
                .cliente(solicitacao.getCliente())
                .loja(loja)
                .orcamento(orcamento)
                .valorProdutos(valorProdutos)
                .valorFrete(valorFrete)
                .valorTotal(valorProdutos.add(valorFrete))
                .freteServico(frete.name() != null ? frete.name() : "Frete")
                .fretePrazoDias(frete.deliveryTime() != null ? frete.deliveryTime() : 0)
                .build();

        // Uma linha só, com o valor TOTAL combinado (o preço do produto-base não vale aqui)
        pedido.getItens().add(ItemPedido.builder()
                .pedido(pedido).produto(produto).quantidade(1).precoUnitario(valorProdutos).build());

        // Histórico do endereço, igual ao checkout do carrinho
        pedido.setEnderecoEntrega(enderecoRepository.save(copiar(enderecoCliente)));
        return pedidoRepository.save(pedido);
    }

    @Transactional(readOnly = true)
    public List<PedidoResponse> listarDoCliente(UUID usuarioId) {
        return pedidoRepository.findByClienteIdOrderByDataCriacaoDesc(usuarioId).stream()
                .map(PedidoResponse::de).toList();
    }

    @Transactional(readOnly = true)
    public PedidoResponse buscarDoCliente(UUID usuarioId, Long id) {
        return PedidoResponse.de(obterDoCliente(usuarioId, id));
    }

    // para recusar o pedido somente caso pagamento recusado ou pendente

    @Transactional
    public PedidoResponse cancelar(UUID usuarioId, Long id) {
        Pedido pedido = obterDoCliente(usuarioId, id);
        mudarStatus(pedido, StatusPedido.CANCELADO);
        // Pedido personalizado é feito sob encomenda: nunca baixou estoque, então não há o que devolver
        if (pedido.getOrcamento() == null) {
            pedido.getItens().forEach(i ->
                    produtoRepository.devolverEstoque(i.getProduto().getId(), i.getQuantidade()));
        }
        return PedidoResponse.de(pedido);
    }

    // VENDEDOR

    // Listar
    @Transactional(readOnly = true)
    public List<PedidoResponse> listarDaLoja(UUID usuarioId, StatusPedido status) {
        Long lojaId = lojaDoVendedor(usuarioId).getId();
        List<Pedido> pedidos = (status == null)
                ? pedidoRepository.findByLojaIdOrderByDataCriacaoDesc(lojaId)
                : pedidoRepository.findByLojaIdAndStatusOrderByDataCriacaoDesc(lojaId, status);
        return pedidos.stream().map(PedidoResponse::de).toList();
    }

    //buscar
    @Transactional(readOnly = true)
    public PedidoResponse buscarDaLoja(UUID usuarioId, Long id) {
        return PedidoResponse.de(obterDaLoja(usuarioId, id));
    }


    //atualizar
    @Transactional
    public PedidoResponse atualizarStatus(UUID usuarioId, Long id, AtualizarStatusPedidoRequest req) {
        Pedido pedido = obterDaLoja(usuarioId, id);
        StatusPedido novo = req.status();

        if (!STATUS_DO_VENDEDOR.contains(novo)) {
            throw new RegraNegocioException(
                    "O vendedor só pode definir EM_PRODUCAO, PRONTO, ENVIADO ou ENTREGUE.");
        }
        String rastreio = Textos.vazioParaNull(req.codigoRastreio());
        if (novo == StatusPedido.ENVIADO && rastreio == null) {
            throw new RegraNegocioException("Informe o código de rastreio para marcar como ENVIADO.");
        }

        mudarStatus(pedido, novo);
        if (novo == StatusPedido.ENVIADO) {
            pedido.setCodigoRastreio(rastreio);
        }
        return PedidoResponse.de(pedido);
    }

    // Metodos

    private Pedido montarPedido(Usuario cliente, List<ItemCarrinho> daLoja,
                                Endereco destino, CriarPedidoRequest.FreteEscolhido escolha) {
        Loja loja = daLoja.get(0).getProduto().getLoja();

        BigDecimal valorProdutos = daLoja.stream()
                .map(i -> i.getProduto().getPreco().multiply(BigDecimal.valueOf(i.getQuantidade())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // O preço do frete vem SEMPRE de uma cotação feita agora, nunca do que o navegador mandou
        SuperFreteOpcao frete = freteService.cotarLoja(destino, daLoja).stream()
                .filter(o -> Objects.equals(o.id(), escolha.servicoId()))
                .findFirst()
                .orElseThrow(() -> new RegraNegocioException("O frete escolhido para a loja \""
                        + loja.getNome() + "\" não está disponível. Atualize as opções de frete."));

        BigDecimal valorFrete = frete.price().setScale(2, RoundingMode.HALF_UP);

        // Se o valor mudou desde que o cliente viu na tela, avisamos em vez de cobrar outro valor
        if (valorFrete.compareTo(escolha.valorEsperado()) != 0) {
            throw new RegraNegocioException("O frete da loja \"" + loja.getNome() + "\" mudou para R$ "
                    + valorFrete.toPlainString().replace('.', ',') + ". Confira e finalize novamente.");
        }

        Pedido pedido = Pedido.builder()
                .cliente(cliente)
                .loja(loja)
                .valorProdutos(valorProdutos)
                .valorFrete(valorFrete)
                .valorTotal(valorProdutos.add(valorFrete))                       // RN008
                .freteServico(frete.name() != null ? frete.name() : "Frete")
                .fretePrazoDias(frete.deliveryTime() != null ? frete.deliveryTime() : 0)
                .build();

        // Preço não muda se a loja trocar depois do pedido
        daLoja.forEach(i -> pedido.getItens().add(ItemPedido.builder()
                .pedido(pedido).produto(i.getProduto()).quantidade(i.getQuantidade())
                .precoUnitario(i.getProduto().getPreco()).build()));
        return pedido;
    }



    private Endereco copiar(Endereco end) {
        Endereco cliente = new Endereco();
        cliente.setCep(end.getCep());
        cliente.setLogradouro(end.getLogradouro());
        cliente.setNumero(end.getNumero());
        cliente.setComplemento(end.getComplemento());
        cliente.setBairro(end.getBairro());
        cliente.setCidade(end.getCidade());
        cliente.setUf(end.getUf());
        return cliente;

    }

    private void mudarStatus(Pedido pedido, StatusPedido novo) {
        if (!pedido.getStatus().podeIrPara(novo)) {
            throw new RegraNegocioException(
                    "Transição inválida de status do pedido: " + pedido.getStatus() + " -> " + novo + ".");
        }
        pedido.setStatus(novo);
    }

    private Pedido obterDoCliente(UUID usuarioId, Long id) {
        return pedidoRepository.findByIdAndClienteId(id, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
    }

    private Pedido obterDaLoja(UUID usuarioId, Long id) {
        return pedidoRepository.findByIdAndLojaId(id, lojaDoVendedor(usuarioId).getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
    }

    private Loja lojaDoVendedor(UUID usuarioId) {
        return lojaRepository.findByProprietarioId(usuarioId)
                .orElseThrow(() -> new RegraNegocioException("Você ainda não possui uma loja."));
    }

}

