package com.horizon.Cosplayforge.dto;

import com.horizon.Cosplayforge.model.Avaliacao;

import java.time.LocalDateTime;

public record AvaliacaoResponse(
        Long id,
        Long pedidoId,
        Long produtoId,        // null = avaliação da loja
        String produtoNome,
        Long lojaId,
        String lojaNome,
        String clienteNome,
        Integer nota,
        String comentario,
        LocalDateTime dataAvaliacao

) {
    // Para a vitrine: o nome do cliente aparece reduzido ("Maria S.") para proteger a privacidade.
    public static AvaliacaoResponse publica(Avaliacao a) {
        return de(a, nomeReduzido(a.getCliente().getNome()));
    }
    // Para o próprio cliente e para o vendedor da loja avaliada: nome completo.
    public static AvaliacaoResponse completa(Avaliacao a) {
        return de(a, a.getCliente().getNome());
    }

    private static AvaliacaoResponse de(Avaliacao a, String clienteNome) {
        return new AvaliacaoResponse(
                a.getId(),
                a.getPedido().getId(),
                a.getProduto() == null ? null : a.getProduto().getId(),
                a.getProduto() == null ? null : a.getProduto().getNome(),
                a.getPedido().getLoja().getId(),
                a.getPedido().getLoja().getNome(),
                clienteNome,
                a.getNota(),
                a.getComentario(),
                a.getDataAvaliacao());
    }

    static String nomeReduzido(String nome) {
        if (nome == null || nome.isBlank()) {
            return "Cliente";
        }
        String[] partes = nome.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0];
        }
        String ultimo = partes[partes.length - 1];
        return partes[0] + " " + Character.toUpperCase(ultimo.charAt(0)) + ".";
    }
}
