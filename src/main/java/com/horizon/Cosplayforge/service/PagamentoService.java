package com.horizon.Cosplayforge.service;

import com.horizon.Cosplayforge.client.MercadoPagoClient;
import com.horizon.Cosplayforge.exception.RecursoNaoEncontradoException;
import com.horizon.Cosplayforge.exception.RegraNegocioException;
import com.horizon.Cosplayforge.model.Pagamento;
import com.horizon.Cosplayforge.model.Pedido;
import com.horizon.Cosplayforge.model.StatusPagamento;
import com.horizon.Cosplayforge.model.StatusPedido;
import com.horizon.Cosplayforge.repository.PagamentoRepository;
import com.horizon.Cosplayforge.repository.PedidoRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PagamentoService {

    private final PedidoRepository pedidoRepository;
    private final PagamentoRepository pagamentoRepository;
    private final MercadoPagoClient mp;
    @Value("${app.public-url}") private String publicUrl;

    @Transactional
    public Map<String, Object> pagar(UUID usuarioId, Long pedidoId, Map<String, Object> formData) {
        Pedido pedido = pedidoRepository.findByIdAndClienteId(pedidoId, usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));

        if (pedido.getStatus() != StatusPedido.PENDENTE
                && pedido.getStatus() != StatusPedido.PAGAMENTO_RECUSADO) {
            throw new RegraNegocioException("Este pedido não está aguardando pagamento.");
        }

        String tipo = String.valueOf(formData.getOrDefault("tipo", "credit_card"));
        if (!tipo.equals("credit_card") && !tipo.equals("debit_card")) {
            throw new RegraNegocioException("Por enquanto só aceitamos cartão de crédito ou débito.");
        }

        if (pedido.getStatus() == StatusPedido.PAGAMENTO_RECUSADO) {
            pedido.setStatus(StatusPedido.PENDENTE);              // nova tentativa
        }

        Pagamento pg = new Pagamento();
        pg.setPedido(pedido);
        pg.setValor(pedido.getValorTotal());
        pg = pagamentoRepository.save(pg);

        // O valor vem SEMPRE do servidor, como texto "00.00"
        String valor = pedido.getValorTotal().setScale(2, RoundingMode.HALF_UP).toPlainString();

        Map<String, Object> metodo = new HashMap<>();
        metodo.put("id", formData.get("payment_method_id"));
        metodo.put("type", tipo);
        metodo.put("token", formData.get("token"));
        metodo.put("installments", formData.get("installments") != null ? formData.get("installments") : 1);

        Map<String, Object> pagamento = new HashMap<>();
        pagamento.put("amount", valor);
        pagamento.put("payment_method", metodo);

        Map<String, Object> body = new HashMap<>();
        body.put("type", "online");
        body.put("processing_mode", "automatic");
        body.put("total_amount", valor);
        body.put("external_reference", String.valueOf(pedido.getId()));
        body.put("transactions", Map.of("payments", List.of(pagamento)));

        if (formData.get("payer") instanceof Map<?, ?> p) {
            Map<String, Object> payer = new HashMap<>();
            if (p.get("email") != null) payer.put("email", p.get("email"));
            if (p.get("identification") != null) payer.put("identification", p.get("identification"));
            body.put("payer", payer);
        }

        Map<String, Object> resp = mp.criarOrder(body, "pedido-" + pedido.getId() + "-pg-" + pg.getId());

        pg.setMercadoPagoPaymentId(String.valueOf(resp.get("id")));   // aqui fica o id da ORDER
        Map<String, Object> transacao = primeiroPagamento(resp);
        aplicar(pg, String.valueOf(transacao.get("status")));
        return montarResposta(pg, transacao);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> primeiroPagamento(Map<String, Object> order) {
        if (order.get("transactions") instanceof Map<?, ?> t
                && t.get("payments") instanceof List<?> lista
                && !lista.isEmpty()
                && lista.get(0) instanceof Map<?, ?> p) {
            return (Map<String, Object>) p;
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> montarResposta(Pagamento pg, Map<String, Object> respostaMP) {
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("pagamentoId", pg.getId());
        resultado.put("status", pg.getStatus());
        resultado.put("statusPedido", pg.getPedido().getStatus());
        resultado.put("statusMp", respostaMP.get("status"));
        resultado.put("detalhe", respostaMP.get("status_detail"));

        return resultado;
    }

    /** Usado pelo webhook: consulta a ORDER no Mercado Pago e aplica o status. */
    @Transactional
    public void sincronizarOrder(String orderId) {
        Pagamento pg = pagamentoRepository.findByMercadoPagoPaymentId(orderId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pagamento não encontrado."));
        Map<String, Object> order = mp.buscarOrder(orderId);
        Map<String, Object> transacao = primeiroPagamento(order);
        Object status = transacao.get("status") != null ? transacao.get("status") : order.get("status");
        aplicar(pg, String.valueOf(status));
    }

    /** Idempotente: se o status não mudou, não faz nada. */
    private void aplicar(Pagamento pg, String statusMp) {
        StatusPagamento novo = switch (statusMp) {
            case "processed" -> StatusPagamento.APROVADO;
            case "failed" -> StatusPagamento.RECUSADO;
            case "canceled", "cancelled", "expired" -> StatusPagamento.CANCELADO;
            case "refunded", "charged_back" -> StatusPagamento.ESTORNADO;
            default -> StatusPagamento.PENDENTE;     // created, processing, action_required, in_review
        };
        if (pg.getStatus() == novo) return;
        pg.setStatus(novo);

        Pedido p = pg.getPedido();
        switch (novo) {
            case PENDENTE -> avancar(p, StatusPedido.PAGAMENTO_EM_ANALISE);
            case APROVADO -> { avancar(p, StatusPedido.PAGAMENTO_EM_ANALISE); avancar(p, StatusPedido.PAGO); }
            case RECUSADO -> { avancar(p, StatusPedido.PAGAMENTO_EM_ANALISE); avancar(p, StatusPedido.PAGAMENTO_RECUSADO); }
            default -> { }
        }
    }

    private void avancar(Pedido p, StatusPedido destino) {
        if (p.getStatus() != destino && p.getStatus().podeIrPara(destino)) p.setStatus(destino);
    }
}