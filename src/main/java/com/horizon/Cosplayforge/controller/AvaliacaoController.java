package com.horizon.Cosplayforge.controller;

import com.horizon.Cosplayforge.dto.AvaliacaoResponse;
import com.horizon.Cosplayforge.dto.AvaliacoesProdutoResponse;
import com.horizon.Cosplayforge.dto.CriarAvaliacaoRequest;
import com.horizon.Cosplayforge.security.UsuarioLogado;
import com.horizon.Cosplayforge.service.AvaliacaoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AvaliacaoController {

    private final AvaliacaoService avaliacaoService;

    @PostMapping("/pedidos/{pedidoId}/avaliacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public AvaliacaoResponse avaliar(@AuthenticationPrincipal UsuarioLogado usuario,
                                     @PathVariable("pedidoId") Long pedidoId,
                                     @Valid @RequestBody CriarAvaliacaoRequest requisicao) {
        return avaliacaoService.criar(usuario.id(), pedidoId, requisicao);
    }

    // O que o cliente já avaliou neste pedido
    @GetMapping("/pedidos/{pedidoId}/avaliacoes")
    public List<AvaliacaoResponse> doPedido(@AuthenticationPrincipal UsuarioLogado usuario,
                                            @PathVariable("pedidoId") Long pedidoId) {
        return avaliacaoService.listarDoPedido(usuario.id(), pedidoId);
    }

    @GetMapping("/produtos/{produtoId}/avaliacoes")
    public AvaliacoesProdutoResponse doProduto(@PathVariable("produtoId") Long produtoId) {
        return avaliacaoService.buscarDoProduto(produtoId);
    }
}
