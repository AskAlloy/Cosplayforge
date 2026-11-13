package com.horizon.Cosplayforge.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.horizon.Cosplayforge.model.Orcamento;
import com.horizon.Cosplayforge.model.StatusOrcamento;

public record OrcamentoResponse(
        Long id,
        BigDecimal valor,
        Integer prazoDias,
        String descricao,
        StatusOrcamento status,
        LocalDateTime dataAtualizacao
) {
    public static OrcamentoResponse de(Orcamento o) {
        return new OrcamentoResponse(o.getId(), o.getValor(), o.getPrazoDias(), o.getDescricao(),
                o.getStatus(), o.getDataAtualizacao());
    }
}
