package com.horizon.Cosplayforge.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.horizon.Cosplayforge.dto.AceitarOrcamentoRequest;
import com.horizon.Cosplayforge.dto.CriarSolicitacaoRequest;
import com.horizon.Cosplayforge.dto.FreteResponse;
import com.horizon.Cosplayforge.dto.PedidoResponse;
import com.horizon.Cosplayforge.dto.SolicitacaoResponse;
import com.horizon.Cosplayforge.security.UsuarioLogado;
import com.horizon.Cosplayforge.service.SolicitacaoService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Lado do cliente: pedir personalização, acompanhar o orçamento e aceitar ou recusar. */
@RestController
@RequestMapping("/api/solicitacoes")
@RequiredArgsConstructor
public class SolicitacaoController {

    private final SolicitacaoService solicitacaoService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SolicitacaoResponse criar(@AuthenticationPrincipal UsuarioLogado usuario,
                                     @Valid @RequestBody CriarSolicitacaoRequest requisicao) {
        return solicitacaoService.criar(usuario.id(), requisicao);
    }

    @GetMapping
    public List<SolicitacaoResponse> listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return solicitacaoService.listarDoCliente(usuario.id());
    }

    @GetMapping("/{id}")
    public SolicitacaoResponse buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable("id") Long id) {
        return solicitacaoService.buscarDoCliente(usuario.id(), id);
    }

    @GetMapping("/{id}/frete")
    public FreteResponse cotarFrete(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable("id") Long id,
                                    @RequestParam("enderecoId") Long enderecoId) {
        return solicitacaoService.cotarFrete(usuario.id(), id, enderecoId);
    }

    // Aceitar cria o pedido: devolve o pedido já no formato de /api/pedidos
    @PostMapping("/{id}/aceitar")
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoResponse aceitar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable("id") Long id,
                                  @Valid @RequestBody AceitarOrcamentoRequest requisicao) {
        return solicitacaoService.aceitar(usuario.id(), id, requisicao);
    }

    @PostMapping("/{id}/recusar")
    public SolicitacaoResponse recusar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable("id") Long id) {
        return solicitacaoService.recusarOrcamento(usuario.id(), id);
    }
}
