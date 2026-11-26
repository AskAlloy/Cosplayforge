package com.horizon.Cosplayforge.controller.vendedor;

import com.horizon.Cosplayforge.dto.AvaliacoesLojaResponse;
import com.horizon.Cosplayforge.security.UsuarioLogado;
import com.horizon.Cosplayforge.service.AvaliacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vendedor/avaliacoes")
@RequiredArgsConstructor
public class VendedorAvaliacaoController {

    private final AvaliacaoService avaliacaoService;

    @GetMapping
    public AvaliacoesLojaResponse listar(@AuthenticationPrincipal UsuarioLogado usuario) {
        return avaliacaoService.listarDaLoja(usuario.id());
    }
}