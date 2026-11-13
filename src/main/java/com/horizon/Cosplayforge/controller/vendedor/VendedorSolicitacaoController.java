package com.horizon.Cosplayforge.controller.vendedor;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.horizon.Cosplayforge.dto.EnviarOrcamentoRequest;
import com.horizon.Cosplayforge.dto.RecusarSolicitacaoRequest;
import com.horizon.Cosplayforge.dto.SolicitacaoResponse;
import com.horizon.Cosplayforge.model.StatusSolicitacao;
import com.horizon.Cosplayforge.security.UsuarioLogado;
import com.horizon.Cosplayforge.service.SolicitacaoService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/vendedor/solicitacoes")
@RequiredArgsConstructor
public class VendedorSolicitacaoController {

    private final SolicitacaoService solicitacaoService;

    @GetMapping
    public List<SolicitacaoResponse> listar(@AuthenticationPrincipal UsuarioLogado usuario,
                                            @RequestParam(name = "status", required = false) StatusSolicitacao status) {
        return solicitacaoService.listarDaLoja(usuario.id(), status);
    }

    @GetMapping("/{id}")
    public SolicitacaoResponse buscar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable("id") Long id) {
        return solicitacaoService.buscarDaLoja(usuario.id(), id);
    }

    // Cria o orçamento (ou revisa o existente) e envia ao cliente
    @PutMapping("/{id}/orcamento")
    public SolicitacaoResponse enviarOrcamento(@AuthenticationPrincipal UsuarioLogado usuario,
                                               @PathVariable("id") Long id,
                                               @Valid @RequestBody EnviarOrcamentoRequest requisicao) {
        return solicitacaoService.enviarOrcamento(usuario.id(), id, requisicao);
    }

    @PostMapping("/{id}/recusar")
    public SolicitacaoResponse recusar(@AuthenticationPrincipal UsuarioLogado usuario, @PathVariable("id") Long id,
                                       @Valid @RequestBody(required = false) RecusarSolicitacaoRequest requisicao) {
        return solicitacaoService.recusar(usuario.id(), id, requisicao == null ? null : requisicao.motivo());
    }
}
